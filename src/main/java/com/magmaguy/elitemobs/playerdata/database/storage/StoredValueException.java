package com.magmaguy.elitemobs.playerdata.database.storage;

/** A stored value that cannot be read. The caller keeps the stored value untouched. */
public class StoredValueException extends Exception {
    public StoredValueException(String message) {
        super(message);
    }

    public StoredValueException(String message, Throwable cause) {
        super(message, cause);
    }
}
