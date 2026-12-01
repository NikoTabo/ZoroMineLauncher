package zoro.application.ports;

import zoro.domain.model.PackState;

/**
 * Хранилище долговременного состояния установки (реестр владения, защита, снимок сервера).
 */
public interface StateStore {
    PackState load();

    void save(PackState state);
}
