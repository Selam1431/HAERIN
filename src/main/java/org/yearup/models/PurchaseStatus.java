package org.yearup.models;

// Whether the missing amount can be bought. Independent of CoverageStatus: an
// ingredient can be partly in the cart while the rest is out of stock.
public enum PurchaseStatus
{
    NOT_NEEDED, AVAILABLE, INSUFFICIENT_STOCK, NOT_SOLD
}
