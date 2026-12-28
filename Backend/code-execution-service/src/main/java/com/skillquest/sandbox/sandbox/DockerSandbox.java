package com.skillquest.sandbox.sandbox;

import com.skillquest.sandbox.exception.SandboxUnavailableException;
import com.skillquest.sandbox.domain.ExecutionSandboxPolicy;
import com.skillquest.sandbox.domain.ProgrammingLanguage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Execute du code non fiable dans un conteneur Docker EPHEMERE et BRIDE
 * (blueprint, risque n°1 "code malveillant" -> "Sandbox Docker ephemere, bridee en CPU, timeout 2s").
 *
 * Pour chaque execution :
 *   docker run --rm             conteneur detruit a la fin
 *     --network none            pas d'acces reseau
 *     --memory / --cpus         RAM et CPU limites
 *     --pids-limit 64           pas de "fork bomb"
 *     --read-only + /tmp        systeme de fichiers en lecture seule
 *     --cap-drop ALL            aucun privilege Linux
 *     --user 65534              utilisateur "nobody", jamais root
 *     -v code:/code:ro          le code est monte en lecture seule
 * + un timeout : au-dela, le conteneur est tue.
 */
@Component
public class DockerSandbox {

    private static final Logger log = LoggerFactory.getLogger(DockerSandbox.class);

    private static final String MEMORY_MARKER = "__SQ_MEM__:";
    private static final Pattern MEMORY_LINE = Pattern.compile(Pattern.quote(MEMORY_MARKER) + "(\\d+)\\s*");
    private static final int MAX_OUTPUT_CHARS = 64 * 1024;

    @Value("${sandbox.docker-command:docker}")
    private String dockerCommand;

    @Value("${sandbox.startup-grace-seconds:5}")
    private int startupGraceSeconds;

    @Value("${sandbox.cpus:0.5}")
    private String cpus;

    @Value("${sandbox.work-volume:}")
    private String workVolume = "";

    @Value("${sandbox.work-dir:}")
    private String workRoot = "";

    /** Docker repond-il ? (Docker Desktop lance) */
    public boolean isAvailable() {
        try {
            Process p = new ProcessBuilder(dockerCommand, "version", "--format", "{{.Server.Version}}")
                    .redirectErrorStream(true)
                    .start();
            if (!p.waitFor(10, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Telecharge les images des langages qui manquent sur ce poste. Un echec est journalise, sans plus. */
    public void prepareImages() {
        for (ProgrammingLanguage language : ProgrammingLanguage.values()) {
            String image = language.getDockerImage();
            if (!docker(10, "image", "inspect", image) && !docker(300, "pull", image)) {
                log.warn("Docker image {} could not be prepared", image);
            }
        }
    }

    private boolean docker(int timeoutSeconds, String... args) {
        List<String> command = new ArrayList<>(List.of(dockerCommand));
        command.addAll(List.of(args));
        try {
            Process p = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * Lance le programme une fois, avec inputData sur son entree standard.
     * @param timeoutSeconds temps maximum accorde au programme
     */
    public SandboxOutcome run(ProgrammingLanguage language, String sourceCode, String inputData,
                              int timeoutSeconds, ExecutionSandboxPolicy policy) {
        String containerName = "sq-sandbox-" + UUID.randomUUID();
        Path workDir = null;
        Path inputFile = null;
        Path outFile = null;
        Path errFile = null;
        try {
            workDir = workRoot.isBlank() ? Files.createTempDirectory("sq-code-")
                    : Files.createTempDirectory(Path.of(workRoot), "sq-code-");
            Files.writeString(workDir.resolve(language.getFileName()), sourceCode, StandardCharsets.UTF_8);
            makeReadableByContainer(workDir);

            inputFile = Files.createTempFile("sq-in-", ".txt");
            Files.writeString(inputFile, inputData == null ? "" : inputData, StandardCharsets.UTF_8);
            outFile = Files.createTempFile("sq-out-", ".txt");
            errFile = Files.createTempFile("sq-err-", ".txt");

            List<String> command = buildCommand(containerName, workDir, language, policy);
            ProcessBuilder pb = new ProcessBuilder(command)
                    .redirectInput(inputFile.toFile())     // inputData -> stdin du programme
                    .redirectOutput(outFile.toFile())
                    .redirectError(errFile.toFile());

            long start = System.nanoTime();
            Process process = pb.start();
            boolean finished = process.waitFor(timeoutSeconds + startupGraceSeconds, TimeUnit.SECONDS);
            int durationMs = (int) ((System.nanoTime() - start) / 1_000_000);

            if (!finished) {
                forceRemove(containerName);          // tue le conteneur
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
            int exitCode = finished ? process.exitValue() : -1;

            String stdout = readLimited(outFile);
            String rawStderr = readLimited(errFile);
            Double memoryMb = extractMemoryMb(rawStderr);
            String stderr = MEMORY_LINE.matcher(rawStderr).replaceAll("").trim();

            return new SandboxOutcome(stdout, stderr, exitCode, !finished, durationMs, memoryMb);

        } catch (IOException e) {
            throw new SandboxUnavailableException("Impossible de lancer Docker : " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            forceRemove(containerName);
            throw new SandboxUnavailableException("Execution interrompue");
        } finally {
            deleteQuietly(inputFile);
            deleteQuietly(outFile);
            deleteQuietly(errFile);
            deleteDirectoryQuietly(workDir);
        }
    }

    private List<String> buildCommand(String containerName, Path workDir, ProgrammingLanguage language,
                                      ExecutionSandboxPolicy policy) {
        List<String> cmd = new ArrayList<>(List.of(
                dockerCommand, "run", "--rm", "-i",
                "--name", containerName,
                "--memory", policy.getMaxMemoryMb() + "m",
                "--memory-swap", policy.getMaxMemoryMb() + "m",
                "--cpus", cpus,
                "--pids-limit", "64",
                "--read-only",
                "--tmpfs", "/tmp:rw,size=64m",
                "--cap-drop", "ALL",
                "--security-opt", "no-new-privileges",
                "-e", "HOME=/tmp"));
        if (!Boolean.TRUE.equals(policy.getNetworkAccessAllowed())) {
            cmd.addAll(List.of("--network", "none"));
        }
        if (!Boolean.TRUE.equals(policy.getAllowRootExecution())) {
            cmd.addAll(List.of("--user", "65534:65534"));
        }
        // Dans un conteneur, notre chemin n'existe pas pour Docker : on monte le sous-dossier du volume partage
        cmd.addAll(workVolume.isBlank()
                ? List.of("-v", workDir.toAbsolutePath() + ":/code:ro")
                : List.of("--mount", "type=volume,src=" + workVolume + ",dst=/code,volume-subpath="
                        + workDir.getFileName() + ",readonly"));
        cmd.add(language.getDockerImage());

        // lance le programme puis ecrit la memoire max du conteneur sur stderr
        // (cgroup v2 : memory.peak ; ancien cgroup v1 : memory.max_usage_in_bytes)
        String script = language.getRunCommand() + "; c=$?; "
                + "if [ -f /sys/fs/cgroup/memory.peak ]; then "
                + "echo " + MEMORY_MARKER + "$(cat /sys/fs/cgroup/memory.peak) >&2; "
                + "elif [ -f /sys/fs/cgroup/memory/memory.max_usage_in_bytes ]; then "
                + "echo " + MEMORY_MARKER + "$(cat /sys/fs/cgroup/memory/memory.max_usage_in_bytes) >&2; "
                + "fi; exit $c";
        cmd.addAll(List.of("sh", "-c", script));
        return cmd;
    }

    private void forceRemove(String containerName) {
        try {
            Process p = new ProcessBuilder(dockerCommand, "rm", "-f", containerName)
                    .redirectErrorStream(true)
                    .start();
            p.waitFor(10, TimeUnit.SECONDS);
        } catch (IOException e) {
            log.warn("Impossible de supprimer le conteneur {}", containerName);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static Double extractMemoryMb(String stderr) {
        Matcher m = MEMORY_LINE.matcher(stderr);
        if (m.find()) {
            double bytes = Double.parseDouble(m.group(1));
            return Math.round(bytes / (1024 * 1024) * 10) / 10.0;   // 1 decimale
        }
        return null;
    }

    private static String readLimited(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] bytes = in.readNBytes(MAX_OUTPUT_CHARS);
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /** Sous Linux/Mac, le dossier temporaire n'est lisible que par nous : on l'ouvre a "nobody". */
    private static void makeReadableByContainer(Path dir) {
        try {
            Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwxr-xr-x"));
            try (Stream<Path> files = Files.list(dir)) {
                for (Path f : files.toList()) {
                    Files.setPosixFilePermissions(f, PosixFilePermissions.fromString("rw-r--r--"));
                }
            }
        } catch (UnsupportedOperationException | IOException e) {
            // Windows : pas de permissions POSIX, rien a faire
        }
    }

    private static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // fichier temporaire : sera nettoye par le systeme
        }
    }

    private static void deleteDirectoryQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(DockerSandbox::deleteQuietly);
        } catch (IOException ignored) {
            // idem
        }
    }
}
