package qa.framework.kit.evidence.spi;

/** Resultado do teste ao fechar a evidência. */
public record Outcome(Result result, String failureType, String failureMessage) {

    public enum Result { PASSED, FAILED, SKIPPED }

    public static Outcome passed() {
        return new Outcome(Result.PASSED, null, null);
    }

    public static Outcome skipped(String reason) {
        return new Outcome(Result.SKIPPED, null, reason);
    }

    public static Outcome failed(Throwable error) {
        return new Outcome(Result.FAILED, error.getClass().getName(), error.getMessage());
    }
}
