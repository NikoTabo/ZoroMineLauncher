package zoro.application;

/**
 * Фазы синхронизации, отображаемые в UI.
 */
public enum SyncPhase {
    IDLE,
    CONNECTING,
    READING,
    DOWNLOADING,
    DELETING,
    FINISHED,
    CANCELED,
    FAILED
}
