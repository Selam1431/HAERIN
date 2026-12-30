package org.yearup.models;

// How much of a recipe ingredient the customer has. IN_CART means the cart
// holds enough. It never means that the customer owns it or has it at home.
public enum CoverageStatus
{
    IN_CART, PARTIAL, MISSING, CONFIRMED_BY_CUSTOMER, UNCONFIRMED_STAPLE
}
