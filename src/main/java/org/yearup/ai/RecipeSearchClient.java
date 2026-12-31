package org.yearup.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.yearup.models.AiFallbackReason;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;

/**
 * Asks the AI service which recipes are close in meaning to a text. The
 * service keeps a copy of the recipe texts. When that copy is out of date, it
 * is replaced in the background and this search reports INDEXING.
 */
@Component
public class RecipeSearchClient
{
    public record Document(int recipeId, String text)
    {
    }

    record IndexRequest(String version, List<Document> documents)
    {
    }

    record IndexResponse(int recipes, int embedded)
    {
    }

    record SearchRequest(String version, String query)
    {
    }

    record SearchResponse(List<Match> matches)
    {
    }

    record Match(int recipeId, double score)
    {
    }

    private static final Logger LOG =
            LoggerFactory.getLogger(RecipeSearchClient.class);

    private final AiProperties properties;
    private final RestClient searchClient;
    private final RestClient indexClient;
    // More searches than this fall back to keywords instead of waiting.
    private final Semaphore searches = new Semaphore(4);
    private final Semaphore indexing = new Semaphore(1);

    public RecipeSearchClient(AiProperties properties)
    {
        this.properties = properties;
        this.searchClient =
                AiHttp.client(properties, properties.searchTimeout());
        this.indexClient =
                AiHttp.client(properties, properties.indexTimeout());
    }

    /**
     * Compares a text with the recipe texts by meaning, using embeddings.
     *
     * @param query     the customer's words; they are never logged
     * @param version   identifies this exact set of documents
     * @param documents the recipe texts
     * @return recipe ID to similarity, for exactly the given recipes
     * @throws AiUnavailableException if search is switched off, busy, unreachable,
     *         still indexing or returns an unusable answer
     */
    public Map<Integer, Double> search(
            String query, String version, List<Document> documents)
            throws AiUnavailableException
    {
        if (!properties.searchEnabled())
        {
            throw new AiUnavailableException(AiFallbackReason.DISABLED, null);
        }

        if (!searches.tryAcquire())
        {
            throw new AiUnavailableException(AiFallbackReason.BUSY, null);
        }

        long start = System.nanoTime();
        String outcome = "OK";

        try
        {
            SearchResponse response = AiHttp.call(() -> searchClient.post()
                    .uri("/v1/recipes/search")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new SearchRequest(version, query))
                    .retrieve()
                    .body(SearchResponse.class));

            return validated(response, documents);
        }
        catch (AiUnavailableException e)
        {
            outcome = e.getReason().name();

            if (e.getReason() == AiFallbackReason.INDEXING)
            {
                updateIndex(new IndexRequest(version, documents));
            }

            throw e;
        }
        finally
        {
            searches.release();
            // Never log the query: customers may write private things.
            LOG.info("Recipe search outcome={} ms={}", outcome,
                    (System.nanoTime() - start) / 1_000_000);
        }
    }

    // The scores must be about exactly the recipes that were sent.
    private Map<Integer, Double> validated(
            SearchResponse response, List<Document> documents)
            throws AiUnavailableException
    {
        Set<Integer> expected = documents.stream().map(Document::recipeId)
                .collect(Collectors.toSet());
        Map<Integer, Double> scores = new HashMap<>();

        if (response.matches() != null)
        {
            for (Match match : response.matches())
            {
                // Also false for NaN. The margin allows for rounding.
                if (match != null && Math.abs(match.score()) <= 1.001)
                {
                    scores.put(match.recipeId(), match.score());
                }
            }
        }

        if (!scores.keySet().equals(expected)
                || response.matches().size() != expected.size())
        {
            throw new AiUnavailableException(
                    AiFallbackReason.INVALID_RESPONSE, null);
        }

        return scores;
    }

    private void updateIndex(IndexRequest request)
    {
        if (!indexing.tryAcquire())
        {
            return;
        }

        Thread.ofVirtual().name("recipe-index").start(() ->
        {
            try
            {
                IndexResponse response = AiHttp.call(() -> indexClient.put()
                        .uri("/v1/recipes/index")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .body(IndexResponse.class));
                LOG.info("Recipe index updated recipes={} embedded={}",
                        response.recipes(), response.embedded());
            }
            catch (AiUnavailableException e)
            {
                // The next search tries again.
                LOG.warn("Recipe index not updated reason={}", e.getReason());
            }
            finally
            {
                indexing.release();
            }
        });
    }
}
