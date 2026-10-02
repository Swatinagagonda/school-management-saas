package com.schoolmanagement.common.storage;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Keeps stored files in step with the database (Phase 16 review, finding 5).
 *
 * <p>A file is written before the row that points at it is saved. Deleting
 * the old file straight away meant a save that then failed left the row
 * pointing at a file that was gone. Instead the old file goes only once the
 * change is committed, and a new file whose save is rolled back is removed,
 * so nothing is left orphaned either.
 */
@Component
public class StoredFiles {

    private final FileStorage storage;

    public StoredFiles(FileStorage storage) {
        this.storage = storage;
    }

    /**
     * A record's file was replaced: once committed, remove the old one; if
     * rolled back, remove the new one. Either may be null.
     */
    public void replaced(Long schoolId, String newKey, String oldKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            delete(schoolId, oldKey);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                delete(schoolId, status == STATUS_COMMITTED ? oldKey : newKey);
            }
        });
    }

    /** A record's file was removed: delete it once that is committed. */
    public void removed(Long schoolId, String oldKey) {
        replaced(schoolId, null, oldKey);
    }

    private void delete(Long schoolId, String key) {
        if (key != null) {
            storage.delete(schoolId, key);
        }
    }
}
