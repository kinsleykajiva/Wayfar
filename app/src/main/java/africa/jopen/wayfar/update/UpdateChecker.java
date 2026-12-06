package africa.jopen.wayfar.update;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.concurrent.Task;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.awt.Desktop;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Non-blocking GitHub Releases checker. It only notifies and opens the official release page. */
public final class UpdateChecker {
    private static final URI LATEST = URI.create("https://api.github.com/repos/kinsleykajiva/Wayfar/releases/latest");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final ObjectMapper JSON = new ObjectMapper();

    private UpdateChecker() { }

    public static void check(Window owner, String currentVersion, boolean notifyIfCurrent) {
        Task<Result> task = new Task<>() {
            @Override
            protected Result call() {
                return fetch(currentVersion);
            }
        };
        task.setOnSucceeded(event -> show(owner, task.getValue(), notifyIfCurrent));
        task.setOnFailed(event -> {
            // Update checks are optional; a network failure should not interrupt startup.
        });
        Thread.ofVirtual().name("wayfar-update-check").start(task);
    }

    private static Result fetch(String current) {
        try {
            HttpRequest request = HttpRequest.newBuilder(LATEST).timeout(Duration.ofSeconds(12))
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "Wayfar-Desktop-Update-Check").GET().build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return new Result(null, null, false, null);
            JsonNode release = JSON.readTree(response.body());
            String tag = release.path("tag_name").asText("");
            String url = release.path("html_url").asText("");
            String notes = release.path("body").asText("");
            if (tag.isBlank() || url.isBlank()) return new Result(null, null, false, null);
            String latest = tag.replaceFirst("^[vV]", "");
            return new Result(latest, url, compare(latest, current) > 0, notes);
        } catch (Exception ignored) {
            return new Result(null, null, false, null);
        }
    }

    private static int compare(String left, String right) {
        String[] a = left.split("[.+-]", 3), b = right.replaceFirst("^[vV]", "").split("[.+-]", 3);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? number(a[i]) : 0;
            int y = i < b.length ? number(b[i]) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private static int number(String part) {
        try { return Integer.parseInt(part.replaceAll("\\D.*$", "")); }
        catch (RuntimeException ignored) { return 0; }
    }

    private static void show(Window owner, Result result, boolean notifyIfCurrent) {
        if (result.version == null || (!result.newer && !notifyIfCurrent)) return;
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        if (owner != null) alert.initOwner(owner);
        alert.setTitle("Wayfar Updates");
        alert.setHeaderText(result.newer ? "Wayfar " + result.version + " is available" : "Wayfar is up to date");
        alert.setContentText(result.newer
                ? "Open the official release page to download the installer for this device. Your profiles and saved connections remain in your user data folder."
                : "You are running the latest published version.");
        ButtonType open = new ButtonType(result.newer ? "View download" : "OK");
        alert.getButtonTypes().setAll(open, ButtonType.CANCEL);
        alert.showAndWait().filter(open::equals).ifPresent(button -> {
            if (result.newer) try { Desktop.getDesktop().browse(URI.create(result.url)); }
            catch (Exception ignored) { }
        });
    }

    private record Result(String version, String url, boolean newer, String notes) { }
}
