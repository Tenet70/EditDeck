package com.yamldeck.session;

/**
 * Represents a pending chat-input prompt for a player editing a value.
 */
public final class PendingInput {

    public enum InputType {
        NUMBER,
        STRING,
        LIST_ADD
    }

    private final InputType type;
    private final EditSession session;
    private final String fullKeyPath;
    private final int returnPage;
    private final boolean floatingPoint;

    public PendingInput(InputType type, EditSession session, String fullKeyPath, int returnPage, boolean floatingPoint) {
        this.type = type;
        this.session = session;
        this.fullKeyPath = fullKeyPath;
        this.returnPage = returnPage;
        this.floatingPoint = floatingPoint;
    }

    public InputType getType() {
        return type;
    }

    public EditSession getSession() {
        return session;
    }

    public String getFullKeyPath() {
        return fullKeyPath;
    }

    public int getReturnPage() {
        return returnPage;
    }

    public boolean isFloatingPoint() {
        return floatingPoint;
    }
}
