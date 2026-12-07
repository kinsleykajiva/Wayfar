package africa.jopen.wayfar.sftp;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransferQueueTest {
    private static final long TIMEOUT_SECONDS = 5;

    @Test
    void enqueueingMoreJobsKeepsTheRunningJobAliveAndRunsInOrder() throws Exception {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch idle = new CountDownLatch(1);
        List<Integer> order = new CopyOnWriteArrayList<>();
        TransferQueue queue = new TransferQueue(new TransferQueue.Listener() {
            @Override public void idle() { idle.countDown(); }
        });

        TransferQueue.Job first = queue.enqueue("first", context -> {
            order.add(1);
            firstStarted.countDown();
            assertTrue(releaseFirst.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        });
        assertTrue(firstStarted.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "first job should start");

        TransferQueue.Job second = queue.enqueue("second", context -> order.add(2));
        TransferQueue.Job third = queue.enqueue("third", context -> order.add(3));

        assertEquals(3, queue.activeCount(), "the running job and both queued jobs are active");
        assertFalse(first.isCancelled(), "adding jobs must not cancel the running transfer");
        assertEquals(TransferQueue.State.RUNNING, first.state());

        releaseFirst.countDown();
        assertTrue(idle.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "the queue should drain");

        assertEquals(List.of(1, 2, 3), order, "jobs must run first-in, first-out");
        assertEquals(TransferQueue.State.COMPLETED, first.state());
        assertEquals(TransferQueue.State.COMPLETED, second.state());
        assertEquals(TransferQueue.State.COMPLETED, third.state());
        assertFalse(queue.isBusy());
    }

    @Test
    void cancellingTheCurrentJobLetsQueuedJobsContinue() throws Exception {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);
        CountDownLatch idle = new CountDownLatch(1);
        List<String> ran = new CopyOnWriteArrayList<>();
        TransferQueue queue = new TransferQueue(new TransferQueue.Listener() {
            @Override public void idle() { idle.countDown(); }
        });

        TransferQueue.Job first = queue.enqueue("first", context -> {
            ran.add("first");
            context.onCancel(released::countDown);
            firstStarted.countDown();
            assertTrue(released.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            context.checkCancelled();
        });
        assertTrue(firstStarted.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "first job should start");

        TransferQueue.Job second = queue.enqueue("second", context -> ran.add("second"));
        queue.cancelCurrent();

        assertTrue(idle.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "the queue should drain");
        assertEquals(TransferQueue.State.CANCELLED, first.state());
        assertEquals(TransferQueue.State.COMPLETED, second.state());
        assertEquals(List.of("first", "second"), ran, "the next job must still run after a cancellation");
    }

    @Test
    void cancellingAQueuedJobSkipsItWithoutTouchingTheRunningJob() throws Exception {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch idle = new CountDownLatch(1);
        List<String> ran = new CopyOnWriteArrayList<>();
        TransferQueue queue = new TransferQueue(new TransferQueue.Listener() {
            @Override public void idle() { idle.countDown(); }
        });

        TransferQueue.Job first = queue.enqueue("first", context -> {
            ran.add("first");
            firstStarted.countDown();
            assertTrue(releaseFirst.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        });
        assertTrue(firstStarted.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "first job should start");

        TransferQueue.Job skipped = queue.enqueue("skipped", context -> ran.add("skipped"));
        queue.cancel(skipped);
        queue.enqueue("last", context -> ran.add("last"));

        assertEquals(TransferQueue.State.CANCELLED, skipped.state());
        assertFalse(first.isCancelled(), "cancelling a queued job must not cancel the running job");

        releaseFirst.countDown();
        assertTrue(idle.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "the queue should drain");

        assertEquals(List.of("first", "last"), ran, "cancelled queued work must not run");
        assertEquals(TransferQueue.State.COMPLETED, first.state());
    }
}
