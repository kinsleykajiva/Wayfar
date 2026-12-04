module africa.jopen.wayfar {
    requires javafx.controls;
    requires javafx.swing;

    requires atlantafx.base;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.ikonli.materialdesign2;

    // Apache MINA SSHD is on the classpath (unnamed module) to avoid its 16 split packages.
    // The compiler and JVM get --add-reads=africa.jopen.wayfar=ALL-UNNAMED, so code here
    // can still import org.apache.sshd.* classes even though they aren't in named modules.

    requires com.techsenger.jeditermfx.core;
    requires com.techsenger.jeditermfx.ui;
    requires org.jetbrains.annotations;

    requires com.fasterxml.jackson.databind;
    requires com.fasterxml.jackson.datatype.jsr310;
    requires com.dustinredmond.fxtrayicon;
    requires org.slf4j;
    requires java.desktop;
    requires java.logging;
    requires java.prefs;

    exports africa.jopen.wayfar;
    exports africa.jopen.wayfar.ui;
    exports africa.jopen.wayfar.tray;
    exports africa.jopen.wayfar.profile to com.fasterxml.jackson.databind;
    exports africa.jopen.wayfar.paths to com.fasterxml.jackson.databind;

    opens africa.jopen.wayfar.profile to com.fasterxml.jackson.databind;
    opens africa.jopen.wayfar.paths to com.fasterxml.jackson.databind;
    opens africa.jopen.wayfar.settings to com.fasterxml.jackson.databind;
    opens africa.jopen.wayfar.session to com.fasterxml.jackson.databind;
}
