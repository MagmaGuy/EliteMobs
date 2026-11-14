package com.magmaguy.elitemobs.playerdata.database.storage;

/** A saved quest refers to content that is not loaded, such as a deleted quest file. The record is kept as stored. */
public class MissingContentException extends Exception {
    public MissingContentException(String message) {
        super(message);
    }
}
