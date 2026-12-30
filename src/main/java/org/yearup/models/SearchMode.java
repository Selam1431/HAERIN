package org.yearup.models;

// How free text was compared with the recipes
public enum SearchMode
{
    // Every wish was an exact filter, so no text was left to search for.
    NOT_NEEDED,
    // Keywords and meaning
    HYBRID,
    // Keywords only, because the AI service was not available
    KEYWORDS
}
