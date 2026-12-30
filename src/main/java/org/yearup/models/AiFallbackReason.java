package org.yearup.models;

// Why AI was not used
public enum AiFallbackReason
{
    DISABLED, BUSY, UNAVAILABLE, INVALID_RESPONSE,
    // Recipe search only: the search index is being prepared.
    INDEXING
}
