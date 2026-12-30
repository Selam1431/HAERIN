package org.yearup.ai;

import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.yearup.models.AiFallbackReason;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Supplier;

// How every feature connects to the internal AI service
final class AiHttp
{
    private AiHttp()
    {
    }

    static RestClient client(AiProperties properties, Duration readTimeout)
    {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                // Uvicorn does not support the client's HTTP/2 upgrade.
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build());
        factory.setReadTimeout(readTimeout);

        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(factory)
                // Sends a Content-Length, which the AI service requires.
                .bufferContent((uri, method) -> true)
                .build();
    }

    static <T> T call(Supplier<T> request) throws AiUnavailableException
    {
        try
        {
            T answer = request.get();

            if (answer == null)
            {
                throw new AiUnavailableException(
                        AiFallbackReason.INVALID_RESPONSE, null);
            }

            return answer;
        }
        catch (HttpStatusCodeException e)
        {
            throw new AiUnavailableException(reasonFor(e), e);
        }
        catch (ResourceAccessException e)
        {
            throw new AiUnavailableException(AiFallbackReason.UNAVAILABLE, e);
        }
        catch (RestClientException e)
        {
            // The answer was not the expected JSON.
            throw new AiUnavailableException(
                    AiFallbackReason.INVALID_RESPONSE, e);
        }
    }

    private static AiFallbackReason reasonFor(HttpStatusCodeException e)
    {
        return switch (HttpStatus.resolve(e.getStatusCode().value()))
        {
            case TOO_MANY_REQUESTS -> AiFallbackReason.BUSY;
            case BAD_GATEWAY -> AiFallbackReason.INVALID_RESPONSE;
            case CONFLICT -> AiFallbackReason.INDEXING;
            case null, default -> AiFallbackReason.UNAVAILABLE;
        };
    }
}
