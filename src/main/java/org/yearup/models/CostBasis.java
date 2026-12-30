package org.yearup.models;

// What a budget is compared with
public enum CostBasis
{
    FULL_RECIPE, WITH_CART, WITH_CONFIRMED, WITH_CART_AND_CONFIRMED;

    public static CostBasis of(boolean useCart, boolean hasConfirmed)
    {
        if (useCart)
        {
            return hasConfirmed ? WITH_CART_AND_CONFIRMED : WITH_CART;
        }

        return hasConfirmed ? WITH_CONFIRMED : FULL_RECIPE;
    }
}
