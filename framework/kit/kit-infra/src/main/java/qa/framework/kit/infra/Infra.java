package qa.framework.kit.infra;

/** Infraestruturas suportadas pelo kit (ADR-0010). Cada uma tem um provider num módulo próprio. */
public enum Infra {
    /** Módulo qa.framework.kit:kit-postgresql. */
    POSTGRESQL,
    /** Módulo qa.framework.kit:kit-kafka. */
    KAFKA
}
