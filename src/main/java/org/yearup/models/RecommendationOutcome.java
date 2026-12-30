package org.yearup.models;

// Tells an empty list caused by an empty cart from one without matches.
public enum RecommendationOutcome
{
    FOUND, CART_EMPTY, NO_MATCHES
}
