package org.yearup.models;

// Why the chef asks instead of guessing
public enum ClarificationReason
{
    NOTHING_UNDERSTOOD,
    UNRESOLVED_RESTRICTION,
    UNSUPPORTED_RESTRICTION,
    UNSUPPORTED_LIMIT,
    AMBIGUOUS_LIMIT,
    CONFLICT,
    CUISINE_NOT_AVAILABLE,
    SUBSTITUTION_NOT_VERIFIED,
    ACTION_NOT_SUPPORTED
}
