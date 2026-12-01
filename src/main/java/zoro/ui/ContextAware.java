package zoro.ui;

/**
 * Контроллер JavaFX, которому нужно внедрить {@link AppContext}.
 */
public interface ContextAware {
    void setContext(AppContext context);
}
