package africa.jopen.wayfar.settings;

/** Serialisable window position + size; stored inside AppSettings. */
public class WindowBoundsData {
    public double x;
    public double y;
    public double width;
    public double height;
    public boolean maximized;

    public WindowBoundsData() {
    }

    public WindowBoundsData(double x, double y, double width, double height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public boolean isValid() {
        return width > 100 && height > 100 && !Double.isNaN(x) && !Double.isNaN(y);
    }
}
