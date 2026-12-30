package org.yearup.ai;

import java.util.List;

// Messages exchanged with the AI service. It receives sentences and returns
// only the IDs of the ones it picked.
public final class PhraseChoice
{
    private PhraseChoice()
    {
    }

    public record Option(String id, String text)
    {
    }

    // highlights may be empty. The other lists never are.
    public record Request(
            List<Option> openings,
            List<Option> highlights,
            List<Option> closings
    )
    {
    }

    // highlightId is null when there were no highlights.
    public record Selection(
            String openingId, String highlightId, String closingId)
    {
    }
}
