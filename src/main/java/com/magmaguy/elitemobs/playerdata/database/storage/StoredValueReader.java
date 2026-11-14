package com.magmaguy.elitemobs.playerdata.database.storage;

/**
 * Decides how one stored value loads. The JSON column wins when it holds anything. Otherwise the legacy column is
 * read through {@link LegacyObjectReader}, converted, and loaded from that JSON, which the caller then stores. Any
 * failure returns no value and no JSON to store, so nothing is ever written over what could not be read.
 */
public final class StoredValueReader {
    private StoredValueReader() {
    }

    @FunctionalInterface
    public interface JsonDecoder<T> {
        T decode(String json) throws StoredValueException;
    }

    @FunctionalInterface
    public interface LegacyConverter {
        String toJson(Object legacyValue) throws StoredValueException;
    }

    /**
     * @param value        loaded value; null when both columns are empty or reading failed
     * @param migratedJson JSON converted from the legacy column, to store in the JSON column; null otherwise
     * @param failure      why the value could not be read, naming the column; null when it was read or absent
     */
    public record Outcome<T>(T value, String migratedJson, String failure) {
        public boolean failed() {
            return failure != null;
        }
    }

    public static <T> Outcome<T> read(StoredValue storedValue, String json, String legacyBase64,
                                      JsonDecoder<T> decoder, LegacyConverter converter) {
        if (json != null) {
            try {
                return new Outcome<>(decoder.decode(json), null, null);
            } catch (StoredValueException | RuntimeException failure) {
                return failed("column " + storedValue.jsonColumn() + " " + message(failure));
            }
        }
        if (legacyBase64 == null) return new Outcome<>(null, null, null);
        String migrated;
        try {
            migrated = converter.toJson(LegacyObjectReader.read(legacyBase64));
        } catch (StoredValueException | RuntimeException failure) {
            return failed("legacy column " + storedValue.legacyColumn() + " " + message(failure));
        }
        try {
            return new Outcome<>(decoder.decode(migrated), migrated, null);
        } catch (StoredValueException | RuntimeException failure) {
            return failed("legacy column " + storedValue.legacyColumn() + " converted to unreadable JSON: "
                    + message(failure));
        }
    }

    private static <T> Outcome<T> failed(String failure) {
        return new Outcome<>(null, null, failure);
    }

    private static String message(Exception failure) {
        return failure instanceof StoredValueException ? failure.getMessage() : "failed to load: " + failure;
    }
}
