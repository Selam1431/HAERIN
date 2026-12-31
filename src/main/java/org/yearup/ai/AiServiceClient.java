package org.yearup.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.yearup.models.AiFallbackReason;

import java.util.concurrent.Semaphore;

/**
 * Calls the internal AI service. One request at a time, without a queue: the
 * laptop can run one generation, and waiting requests would hold web threads.
 */
@Component
public class AiServiceClient
{
    private static final Logger LOG =
            LoggerFactory.getLogger(AiServiceClient.class);

    private final AiProperties properties;
    private final RestClient restClient;
    private final Semaphore permit = new Semaphore(1);

    public AiServiceClient(AiProperties properties)
    {
        this.properties = properties;

        this.restClient = AiHttp.client(properties, properties.readTimeout());
    }

    /**
     * Asks the model to choose from prepared sentences.
     *
     * @param request the sentences to choose from
     * @return the chosen IDs, which the caller must still check
     * @throws AiUnavailableException if AI is switched off, busy, unreachable, too
     *         slow or returns an unusable answer
     */
    public PhraseChoice.Selection choose(PhraseChoice.Request request)
            throws AiUnavailableException
    {
        if (!properties.enabled())
        {
            throw new AiUnavailableException(AiFallbackReason.DISABLED, null);
        }

        if (!permit.tryAcquire())
        {
            throw new AiUnavailableException(AiFallbackReason.BUSY, null);
        }

        long start = System.nanoTime();
        AiFallbackReason failure = null;

        try
        {
            return send(request);
        }
        catch (AiUnavailableException e)
        {
            failure = e.getReason();
            throw e;
        }
        finally
        {
            permit.release();
            // Timing and outcome only: no prompts, users or carts.
            LOG.info("AI explanation outcome={} ms={}",
                    failure == null ? "OK" : failure,
                    (System.nanoTime() - start) / 1_000_000);
        }
    }

    private PhraseChoice.Selection send(PhraseChoice.Request request)
            throws AiUnavailableException
    {
        return AiHttp.call(() -> restClient.post()
                .uri("/v1/explanations/choice")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(PhraseChoice.Selection.class));
    }
}
