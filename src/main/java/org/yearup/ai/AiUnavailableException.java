package org.yearup.ai;

import org.yearup.models.AiFallbackReason;

public class AiUnavailableException extends Exception
{
    private final AiFallbackReason reason;

    public AiUnavailableException(AiFallbackReason reason, Throwable cause)
    {
        super(reason.name(), cause);
        this.reason = reason;
    }

    public AiFallbackReason getReason()
    {
        return reason;
    }
}
