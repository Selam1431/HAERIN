package org.yearup.models.dto;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

// By default, Jackson silently turns 2.5 into 2. This rejects anything that is
// not a JSON integer, without changing how other endpoints read numbers.
class WholeNumberDeserializer extends ValueDeserializer<Integer>
{
    @Override
    public Integer deserialize(
            JsonParser parser, DeserializationContext context)
    {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT))
        {
            return (Integer) context.handleUnexpectedToken(
                    Integer.class, parser);
        }

        return parser.getIntValue();
    }
}
