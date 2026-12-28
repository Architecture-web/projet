package com.skillquest.sandbox.service;

import com.skillquest.sandbox.exception.SandboxUnavailableException;
import com.skillquest.sandbox.domain.ExecutionResult;
import com.skillquest.sandbox.domain.ExecutionSandboxPolicy;
import com.skillquest.sandbox.domain.ProgrammingLanguage;
import com.skillquest.sandbox.domain.TestCase;
import com.skillquest.sandbox.sandbox.DockerSandbox;
import com.skillquest.sandbox.sandbox.SandboxOutcome;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Lance le code contre une liste de cas de test et compare les sorties.
 * Utilise par /run (synchrone) et par l'EvaluationWorker (/submit, en tache de fond).
 */
@Service
public class EvaluationService {

    private static final int MAX_ERROR_LOG = 4000;

    private final DockerSandbox sandbox;

    @Value("${sandbox.default.max-memory-mb:256}")
    private int defaultMaxMemoryMb;
    @Value("${sandbox.default.max-timeout-seconds:2}")
    private int defaultMaxTimeoutSeconds;
    @Value("${sandbox.default.network-access-allowed:false}")
    private boolean defaultNetworkAccess;
    @Value("${sandbox.default.allow-root-execution:false}")
    private boolean defaultAllowRoot;

    public EvaluationService(DockerSandbox sandbox) {
        this.sandbox = sandbox;
    }

    /** Politique par defaut (ExecutionSandboxPolicy) lue dans application.yml. */
    public ExecutionSandboxPolicy defaultPolicy() {
        return new ExecutionSandboxPolicy(defaultMaxMemoryMb, defaultMaxTimeoutSeconds,
                defaultNetworkAccess, defaultAllowRoot);
    }

    public void requireDockerAvailable() {
        if (!sandbox.isAvailable()) {
            throw new SandboxUnavailableException(
                    "La sandbox Docker est indisponible : lancez Docker Desktop puis reessayez");
        }
    }

    public List<ExecutionResult> runAll(ProgrammingLanguage language, String sourceCode,
                                        List<TestCase> tests, ExecutionSandboxPolicy policy) {
        List<ExecutionResult> results = new ArrayList<>();
        for (TestCase tc : tests) {
            // le test ne peut pas depasser le plafond de la politique
            int timeout = Math.min(tc.getTimeoutSeconds(), policy.getMaxTimeoutSeconds());
            SandboxOutcome out = sandbox.run(language, sourceCode, tc.getInputData(), timeout, policy);
            results.add(toResult(tc, out, timeout));
        }
        return results;
    }

    private ExecutionResult toResult(TestCase tc, SandboxOutcome out, int timeout) {
        ExecutionResult r = new ExecutionResult();
        r.setTestCaseId(tc.getId());
        r.setDurationMs(out.durationMs());
        r.setMemoryUsedMb(out.memoryUsedMb());
        r.setActualOutput(out.stdout());

        if (out.timedOut()) {
            r.setPassed(false);
            r.setErrorLog("Temps limite depasse (" + timeout + " s)");
        } else if (out.outOfMemory()) {
            r.setPassed(false);
            r.setErrorLog("Memoire depassee : le conteneur a ete arrete");
        } else if (out.exitCode() != 0) {
            r.setPassed(false);
            r.setErrorLog(truncate(out.stderr().isBlank()
                    ? "Le programme s'est termine avec le code " + out.exitCode()
                    : out.stderr()));
        } else {
            boolean ok = normalize(out.stdout()).equals(normalize(tc.getExpectedOutput()));
            r.setPassed(ok);
            r.setErrorLog(ok ? null : "Sortie incorrecte");
        }
        return r;
    }

    /** Compare sans tenir compte des fins de ligne Windows ni des espaces en fin de ligne. */
    static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String[] lines = s.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            sb.append(line.stripTrailing()).append('\n');
        }
        return sb.toString().strip();
    }

    private static String truncate(String s) {
        return s.length() <= MAX_ERROR_LOG ? s : s.substring(0, MAX_ERROR_LOG) + "\n... (tronque)";
    }
}
