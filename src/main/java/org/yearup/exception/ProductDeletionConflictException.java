package org.yearup.exception;

// The message is returned to the client, so it must never contain SQL or
// other internal details.
public class ProductDeletionConflictException extends RuntimeException
{
    public ProductDeletionConflictException(String message)
    {
        super(message);
    }

    public ProductDeletionConflictException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
