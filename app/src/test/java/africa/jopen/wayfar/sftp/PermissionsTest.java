package africa.jopen.wayfar.sftp;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PermissionsTest {
    @Test
    void parsesOctalAndDetectsWorldWritableModes() {
        assertEquals(0644, Permissions.permissionBits(Permissions.parseOctal("0644")));
        assertFalse(Permissions.isDangerous(Permissions.parseOctal("0644")));
        assertTrue(Permissions.isDangerous(Permissions.parseOctal("0666")));
        assertEquals("0755", Permissions.octal(Permissions.parseOctal("755")));
    }
}
