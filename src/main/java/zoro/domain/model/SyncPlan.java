package zoro.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Результат планирования синхронизации: что скачать, что заменить, что удалить и что не трогать.
 * Чистая модель без I/O; строится {@code zoro.domain.policy.SyncPlanner}.
 */
public class SyncPlan {
    public final List<PlannedFile> install = new ArrayList<>();
    public final List<PlannedFile> update = new ArrayList<>();
    public final List<PlannedFile> remove = new ArrayList<>();
    public final List<PlannedFile> unchanged = new ArrayList<>();
    public final List<PlannedFile> protectedFiles = new ArrayList<>();
    public final List<PlannedFile> conflicts = new ArrayList<>();

    /** Файлы, которые нужно скачать/перекачать. */
    public List<PlannedFile> toDownload() {
        List<PlannedFile> result = new ArrayList<>(install);
        result.addAll(update);
        return result;
    }

    /** Общее число реальных операций (скачивание + удаление). */
    public int operationsCount() {
        return install.size() + update.size() + remove.size();
    }

    public boolean isEmpty() {
        return operationsCount() == 0;
    }
}
