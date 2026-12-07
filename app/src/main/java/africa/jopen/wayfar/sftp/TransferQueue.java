package africa.jopen.wayfar.sftp;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * FIFO transfer queue. One job runs at a time and enqueueing a new job never
 * interrupts or cancels the running job. Each job has its own cancellation flag
 * and cleanup hook, so cancelling one transfer leaves the rest of the queue intact.
 *
 * <p>The queue is deliberately free of JavaFX types so its ordering can be tested
 * without a toolkit. The UI binds to it through {@link Listener}; callbacks are
 * always delivered on the queue's virtual worker thread and the UI marshals them
 * onto the FX thread.</p>
 */
public final class TransferQueue {
    public enum State { QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED }

    /** The work for one queued transfer. */
    @FunctionalInterface
    public interface Task {
        void run(Context context) throws Exception;
    }

    /** Receives queue lifecycle events. Implementations must be thread-safe. */
    public interface Listener {
        /** A job was added, started, finished or cancelled. */
        default void queueChanged(List<Job> jobs) { }

        /** A job moved to a new state. */
        default void jobStateChanged(Job job) { }

        /** Byte progress for the running job. A negative value means indeterminate. */
        default void jobProgress(Job job, double progress) { }

        /** Nothing is left to run. */
        default void idle() { }
    }

    /** A single queued transfer. Mutable state is guarded by the queue lock. */
    public static final class Job {
        private final long id;
        private final String label;
        private final Task task;
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final List<Runnable> cancelHooks = new CopyOnWriteArrayList<>();
        private volatile State state = State.QUEUED;
        private volatile double progress = -1;
        private volatile Throwable error;

        private Job(long id, String label, Task task) {
            this.id = id;
            this.label = label;
            this.task = task;
        }

        public long id() { return id; }
        public String label() { return label; }
        public State state() { return state; }
        public double progress() { return progress; }
        public Throwable error() { return error; }
        public boolean isCancelled() { return cancelled.get(); }
        public boolean isFinished() {
            return state == State.COMPLETED || state == State.FAILED || state == State.CANCELLED;
        }

        @Override public String toString() { return label; }
    }

    /** Passed to a running task so it can report progress and register cleanup. */
    public static final class Context {
        private final TransferQueue queue;
        private final Job job;

        private Context(TransferQueue queue, Job job) {
            this.queue = queue;
            this.job = job;
        }

        /** True once this job has been asked to stop. */
        public boolean isCancelled() { return job.cancelled.get(); }

        /** Register work (for example closing an SFTP channel) to run on cancellation. */
        public void onCancel(Runnable cleanup) {
            if (cleanup == null) return;
            job.cancelHooks.add(cleanup);
            if (job.cancelled.get()) runQuietly(cleanup);
        }

        /** Report progress from 0..1, or a negative value for indeterminate work. */
        public void progress(double value) {
            boolean clamp = value >= 0;
            double normalised = clamp ? Math.min(1d, value) : -1d;
            job.progress = normalised;
            queue.fireProgress(job, normalised);
        }

        /** Throws when the job has been cancelled, for use between files. */
        public void checkCancelled() {
            if (job.cancelled.get()) throw new CancellationException("Transfer cancelled");
        }
    }

    private final Object lock = new Object();
    private final Deque<Job> pending = new ArrayDeque<>();
    private final List<Job> jobs = new ArrayList<>();
    private final Listener listener;
    private long nextId = 1;
    private boolean running;
    private Job current;

    public TransferQueue() {
        this(new Listener() { });
    }

    public TransferQueue(Listener listener) {
        this.listener = listener == null ? new Listener() { } : listener;
    }

    /**
     * Appends a job to the queue and starts the worker if needed. Enqueueing never
     * interferes with the job that is currently running.
     */
    public Job enqueue(String label, Task task) {
        Job job;
        boolean startWorker;
        synchronized (lock) {
            job = new Job(nextId++, label, task);
            jobs.add(job);
            pending.addLast(job);
            if (!running) {
                running = true;
                startWorker = true;
            } else {
                startWorker = false;
            }
        }
        fireQueueChanged();
        if (startWorker) {
            Thread.ofVirtual().name("sftp-transfer-queue").start(this::runWorker);
        }
        return job;
    }

    /** Number of queued plus running jobs. */
    public int activeCount() {
        synchronized (lock) {
            int count = current == null ? 0 : 1;
            for (Job job : pending) if (job.state == State.QUEUED) count++;
            return count;
        }
    }

    public boolean isBusy() {
        return activeCount() > 0;
    }

    public List<Job> jobs() {
        synchronized (lock) {
            return Collections.unmodifiableList(new ArrayList<>(jobs));
        }
    }

    /** Cancel one job. Queued jobs are removed; the running job is asked to stop. */
    public boolean cancel(Job job) {
        if (job == null) return false;
        List<Runnable> hooks = List.of();
        boolean changed = false;
        synchronized (lock) {
            if (job.state == State.QUEUED) {
                pending.remove(job);
                job.state = State.CANCELLED;
                changed = true;
            } else if (job.state == State.RUNNING) {
                if (job.cancelled.compareAndSet(false, true)) {
                    hooks = new ArrayList<>(job.cancelHooks);
                    changed = true;
                }
            }
        }
        for (Runnable hook : hooks) runQuietly(hook);
        if (changed) {
            fireJobState(job);
            fireQueueChanged();
        }
        return changed;
    }

    public void cancelCurrent() {
        Job active;
        synchronized (lock) {
            active = current;
        }
        cancel(active);
    }

    /** Cancel every queued and running job. */
    public void cancelAll() {
        List<Runnable> hooks = List.of();
        List<Job> cancelled = new ArrayList<>();
        synchronized (lock) {
            for (Job job : pending) {
                if (job.state == State.QUEUED) {
                    job.state = State.CANCELLED;
                    cancelled.add(job);
                }
            }
            pending.clear();
            if (current != null && current.cancelled.compareAndSet(false, true)) {
                hooks = new ArrayList<>(current.cancelHooks);
                cancelled.add(current);
            }
        }
        for (Job job : cancelled) fireJobState(job);
        for (Runnable hook : hooks) runQuietly(hook);
        fireQueueChanged();
    }

    /** Remove completed, failed and cancelled jobs from the display list. */
    public void clearFinished() {
        boolean changed;
        synchronized (lock) {
            changed = jobs.removeIf(job -> job.isFinished() && job != current);
        }
        if (changed) fireQueueChanged();
    }

    private void runWorker() {
        while (true) {
            Job job;
            synchronized (lock) {
                job = pollRunnable();
                if (job == null) {
                    running = false;
                    current = null;
                    // Fire while holding the lock so an enqueue that arrives at the same
                    // moment either starts a new worker afterwards (and reports it) or
                    // lets this idle event be the last one.
                    fireIdle();
                    return;
                }
                current = job;
                job.state = State.RUNNING;
                job.progress = -1;
            }
            fireJobState(job);
            fireProgress(job, -1);
            fireQueueChanged();

            try {
                job.task.run(new Context(this, job));
                job.state = job.cancelled.get() ? State.CANCELLED : State.COMPLETED;
                if (job.state == State.COMPLETED) job.progress = 1;
            } catch (CancellationException cancelled) {
                job.state = State.CANCELLED;
            } catch (Throwable error) {
                if (job.cancelled.get()) {
                    job.state = State.CANCELLED;
                } else {
                    job.state = State.FAILED;
                    job.error = error;
                }
            } finally {
                synchronized (lock) {
                    current = null;
                }
            }
            fireJobState(job);
            fireQueueChanged();
        }
    }

    private Job pollRunnable() {
        while (!pending.isEmpty()) {
            Job next = pending.removeFirst();
            if (next.state == State.QUEUED) return next;
        }
        return null;
    }

    private void fireQueueChanged() {
        try {
            listener.queueChanged(jobs());
        } catch (RuntimeException ignored) {
            // A UI listener must never stop the transfer worker.
        }
    }

    private void fireJobState(Job job) {
        try {
            listener.jobStateChanged(job);
        } catch (RuntimeException ignored) {
            // A UI listener must never stop the transfer worker.
        }
    }

    private void fireProgress(Job job, double progress) {
        try {
            listener.jobProgress(job, progress);
        } catch (RuntimeException ignored) {
            // A UI listener must never stop the transfer worker.
        }
    }

    private void fireIdle() {
        try {
            listener.idle();
        } catch (RuntimeException ignored) {
            // A UI listener must never stop the transfer worker.
        }
    }

    private static void runQuietly(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ignored) {
            // Cancellation cleanup is best effort.
        }
    }
}
