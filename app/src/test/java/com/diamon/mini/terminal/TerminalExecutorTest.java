package com.diamon.mini.terminal;

import com.diamon.mini.R;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Pruebas unitarias del intérprete de la terminal integrada. */
public class TerminalExecutorTest {

    private static final class Recorder implements TerminalExecutor.Callback {
        final StringBuilder output = new StringBuilder();
        final List<String[]> miniproCommands = new ArrayList<>();
        final List<String> appTools = new ArrayList<>();
        volatile File lastWorkingDir;
        volatile CountDownLatch finished = new CountDownLatch(1);
        volatile int lastExitCode = Integer.MIN_VALUE;

        @Override
        public void onOutput(String text) {
            output.append(text);
        }

        @Override
        public void onClearRequested() {
            output.setLength(0);
        }

        @Override
        public void onWorkingDirectoryChanged(File dir) {
            lastWorkingDir = dir;
        }

        @Override
        public void onMiniproCommand(String[] tokens, File workingDir) {
            miniproCommands.add(tokens);
            lastWorkingDir = workingDir;
        }

        @Override
        public void onAppToolCommand(String command) {
            appTools.add(command);
        }

        @Override
        public void onCommandFinished(int exitCode) {
            lastExitCode = exitCode;
            finished.countDown();
        }
    }

    private static final TerminalExecutor.StringProvider EN = (resId, args) -> {
        if (resId == R.string.terminal_cat_not_found) {
            return String.format("cat: %s: No such file or directory", args);
        }
        if (resId == R.string.terminal_interactive_not_supported) {
            return String.format("Interactive command '%s' is not supported in this embedded terminal.", args);
        }
        if (resId == R.string.terminal_shell_aborted) {
            return "Command aborted by user.";
        }
        if (resId == R.string.terminal_help) {
            return "MINIPRO minipro read interactive vault integrity report";
        }
        return "";
    };

    private static File tempRoot() throws Exception {
        File dir = Files.createTempDirectory("terminal-test").toFile();
        dir.deleteOnExit();
        return dir;
    }

    private static void runCommand(TerminalExecutor terminal, Recorder recorder, String cmd)
            throws Exception {
        recorder.finished = new CountDownLatch(1);
        terminal.execute(cmd);
        assertTrue("Comando de terminal no terminó: " + cmd,
                recorder.finished.await(5, TimeUnit.SECONDS));
    }

    @Test
    public void fileCommandsStayInsideWorkspaceSandbox() throws Exception {
        File root = tempRoot();
        Recorder recorder = new Recorder();
        TerminalExecutor terminal = new TerminalExecutor(root, recorder, EN);
        try {
            runCommand(terminal, recorder, "echo hola > nota.txt");
            File nota = new File(root, "nota.txt");
            assertTrue(nota.exists());
            assertEquals("hola", new String(Files.readAllBytes(nota.toPath()),
                    StandardCharsets.UTF_8).trim());

            recorder.output.setLength(0);
            runCommand(terminal, recorder, "cat nota.txt");
            assertTrue(recorder.output.toString().contains("hola"));

            runCommand(terminal, recorder, "mkdir sub");
            runCommand(terminal, recorder, "cd sub");
            recorder.output.setLength(0);
            runCommand(terminal, recorder, "pwd");
            assertTrue(recorder.output.toString().contains("~/sub"));
            assertNotNull(recorder.lastWorkingDir);

            runCommand(terminal, recorder, "cd ..");
            recorder.output.setLength(0);
            runCommand(terminal, recorder, "pwd");
            assertTrue(recorder.output.toString().contains("~"));

            runCommand(terminal, recorder, "mv nota.txt copia.txt");
            assertTrue(new File(root, "copia.txt").exists());
            assertFalse(nota.exists());

            runCommand(terminal, recorder, "cp copia.txt copia2.txt");
            assertTrue(new File(root, "copia2.txt").exists());

            runCommand(terminal, recorder, "rm copia2.txt");
            assertFalse(new File(root, "copia2.txt").exists());
        } finally {
            terminal.destroy();
        }
    }

    @Test
    public void pathTraversalAndRootDeletionAreBlocked() throws Exception {
        File root = tempRoot();
        File outside = Files.createTempFile("outside", ".txt").toFile();
        outside.deleteOnExit();
        Recorder recorder = new Recorder();
        TerminalExecutor terminal = new TerminalExecutor(root, recorder, EN);
        try {
            runCommand(terminal, recorder, "cat ../" + outside.getName());
            assertTrue(recorder.output.toString().contains("No such file"));
            runCommand(terminal, recorder, "rm -rf ~");
            assertTrue(root.exists());
        } finally {
            terminal.destroy();
        }
    }

    @Test
    public void miniproCommandsAreDelegatedWithWorkingDirectory() throws Exception {
        File root = tempRoot();
        Recorder recorder = new Recorder();
        TerminalExecutor terminal = new TerminalExecutor(root, recorder, EN);
        try {
            runCommand(terminal, recorder, "minipro -p 24LC256 -r dump.bin");
            assertEquals(1, recorder.miniproCommands.size());
            String[] first = recorder.miniproCommands.get(0);
            assertEquals("minipro", first[0]);
            assertEquals("-p", first[1]);
            assertEquals("24LC256", first[2]);
            assertEquals("-r", first[3]);
            assertEquals("dump.bin", first[4]);
            assertEquals(root.getCanonicalFile(), recorder.lastWorkingDir.getCanonicalFile());

            runCommand(terminal, recorder, "read backup.bin");
            assertEquals(2, recorder.miniproCommands.size());
            String[] second = recorder.miniproCommands.get(1);
            assertEquals("read", second[0]);
            assertEquals("backup.bin", second[1]);
        } finally {
            terminal.destroy();
        }
    }

    @Test
    public void appToolsAreDelegatedForProGatingAndActivities() throws Exception {
        File root = tempRoot();
        Recorder recorder = new Recorder();
        TerminalExecutor terminal = new TerminalExecutor(root, recorder, EN);
        try {
            runCommand(terminal, recorder, "vault");
            runCommand(terminal, recorder, "integrity");
            runCommand(terminal, recorder, "report");
            runCommand(terminal, recorder, "hex");
            runCommand(terminal, recorder, "diff");
            runCommand(terminal, recorder, "pro");
            runCommand(terminal, recorder, "boveda");
            assertEquals(java.util.Arrays.asList(
                    "vault", "integrity", "report", "hex", "diff", "pro", "vault"),
                    recorder.appTools);
        } finally {
            terminal.destroy();
        }
    }

    @Test
    public void interactiveCommandsAreRejected() throws Exception {
        File root = tempRoot();
        Recorder recorder = new Recorder();
        TerminalExecutor terminal = new TerminalExecutor(root, recorder, EN);
        try {
            runCommand(terminal, recorder, "vi archivo.txt");
            assertTrue(recorder.output.toString().toLowerCase().contains("not supported"));
            assertTrue(recorder.miniproCommands.isEmpty());

            recorder.output.setLength(0);
            runCommand(terminal, recorder, "top");
            assertTrue(recorder.output.toString().toLowerCase().contains("not supported"));

            recorder.output.setLength(0);
            runCommand(terminal, recorder, "logcat");
            assertTrue(recorder.output.toString().toLowerCase().contains("not supported"));

            recorder.output.setLength(0);
            runCommand(terminal, recorder, "logcat -d");
            assertFalse(recorder.output.toString().toLowerCase().contains("not supported"));
        } finally {
            terminal.destroy();
        }
    }

    @Test
    public void systemEntriesStayHiddenFromWorkspaceListing() throws Exception {
        File root = tempRoot();
        File usr = new File(root, "usr");
        assertTrue(usr.mkdirs());
        Files.write(new File(usr, "interno.txt").toPath(), "x".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, ".eeprom_flasher_pro_pass.dat").toPath(),
                "secret".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "rom.bin").toPath(), new byte[]{1, 2, 3});
        Recorder recorder = new Recorder();
        TerminalExecutor terminal = new TerminalExecutor(root, recorder, EN);
        try {
            runCommand(terminal, recorder, "ls -a");
            String listing = recorder.output.toString();
            assertTrue(listing.contains("rom.bin"));
            assertFalse(listing.contains("usr"));
            assertFalse(listing.contains("eeprom_flasher_pro_pass"));
        } finally {
            terminal.destroy();
        }
    }

    @Test
    public void helpMentionsMiniproSyntaxAndInteractiveRestriction() throws Exception {
        File root = tempRoot();
        Recorder recorder = new Recorder();
        TerminalExecutor terminal = new TerminalExecutor(root, recorder, EN);
        try {
            runCommand(terminal, recorder, "help");
            String help = recorder.output.toString();
            assertTrue(help.contains("minipro"));
            assertTrue(help.contains("read"));
            assertTrue(help.toLowerCase().contains("interactive"));
            assertFalse(help.contains("flashrom"));
        } finally {
            terminal.destroy();
        }
    }

    @Test
    public void splitCommandLineSupportsQuotesAndEscapes() {
        String[] tokens = TerminalExecutor.splitCommandLine(
                "minipro -p \"W25Q128FV\" -r 'my rom.bin' -o vcc=5");
        assertEquals(7, tokens.length);
        assertEquals("minipro", tokens[0]);
        assertEquals("W25Q128FV", tokens[2]);
        assertEquals("my rom.bin", tokens[4]);
        assertEquals("vcc=5", tokens[6]);
    }
}
