package com.example.documentqa;

public class TextChunk {

    // Which document this chunk came from
    private final String sourceName;

    // The chunk's position inside that document (1, 2, 3...)
    private final int position;

    // The text of the chunk
    private final String content;

    // Who may see this chunk: EVERYONE, or one group such as FINANCE
    private final String accessGroup;

    // The group every user belongs to; the existing policies are all in it
    public static final String EVERYONE = "ALL";
    // Chunks without a group are visible to everyone, which keeps every existing caller unchanged
    public TextChunk(String sourceName, int position, String content) {
        this(sourceName, position, content, EVERYONE);
    }

    public TextChunk(String sourceName, int position, String content, String accessGroup) {
        // Upper-case letters only (ALL, FINANCE): a typo like "finance " fails here instead
        // of quietly creating a group nobody belongs to
        if (accessGroup == null || !accessGroup.matches("[A-Z]+")) {
            throw new IllegalArgumentException("Access group must be upper-case letters, got: " + accessGroup);
        }
        this.sourceName = sourceName;
        this.position = position;
        this.content = content;
        this.accessGroup = accessGroup;
    }

    public String getSourceName() {
        return sourceName;
    }

    public int getPosition() {
        return position;
    }

    public String getContent() {
        return content;
    }

    public String getAccessGroup() {
        return accessGroup;
    }

    // The one visibility rule: everyone sees EVERYONE's chunks, plus their own group's
    public boolean isVisibleTo(String group) {
        return accessGroup.equals(EVERYONE) || accessGroup.equals(group);
    }

    // A key that is unique across all documents
    public String getKey() {
        return sourceName + "#" + position;
    }
}
