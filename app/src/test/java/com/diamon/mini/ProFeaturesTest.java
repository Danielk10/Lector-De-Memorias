package com.diamon.mini;

import com.diamon.mini.vault.SafetyVaultManager;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Pruebas locales de las funciones Pro que no dependen de UI/Billing. */
public class ProFeaturesTest {

    @Test
    public void vaultSnapshotsRestoreAndPrune() throws Exception {
        File vaultDir = Files.createTempDirectory("vault-test").toFile();
        SafetyVaultManager vault = new SafetyVaultManager(vaultDir);
        byte[] data = "EEPROM-FLASHER-PRO-VAULT".getBytes(StandardCharsets.UTF_8);

        SafetyVaultManager.VaultBackup backup = vault.createPreFlashSnapshot(data, "24LC256@DIP8");
        assertNotNull(backup);
        assertTrue(backup.getFile().exists());
        assertEquals(data.length, backup.getSizeBytes());
        assertEquals(1, vault.listBackups().size());

        File restored = new File(vaultDir, "restored.bin");
        assertTrue(vault.restoreBackup(backup, restored));
        assertArrayEquals(data, Files.readAllBytes(restored.toPath()));

        // Crear copias con nombres de chip distintos (evita colisión del mismo segundo)
        vault.createPreFlashSnapshot(new byte[]{1, 2, 3}, "CHIP_A");
        vault.createPreFlashSnapshot(new byte[]{4, 5, 6}, "CHIP_B");
        vault.createPreFlashSnapshot(new byte[]{7, 8, 9}, "CHIP_C");
        assertTrue(vault.listBackups().size() >= 3);

        vault.pruneOldBackups(2);
        assertEquals(2, vault.listBackups().size());

        List<SafetyVaultManager.VaultBackup> remaining = vault.listBackups();
        assertFalse(remaining.isEmpty());
        assertTrue(vault.deleteBackup(remaining.get(0)));
        assertEquals(1, vault.listBackups().size());
    }
}
