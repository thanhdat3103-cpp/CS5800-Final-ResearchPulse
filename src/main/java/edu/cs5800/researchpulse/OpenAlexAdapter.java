package edu.cs5800.researchpulse;

import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

final class OpenAlexAdapter implements PublicationSource {
    private final ObjectMapper json;
    private final String apiKey;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    OpenAlexAdapter(ObjectMapper json, String apiKey) { this.json = json; this.apiKey = apiKey; }

    public List<Publication> fetch(WorkSearch q) throws SourceFailure {
        String url = "https://api.openalex.org/works?search=" + encode(q.topic())
                + "&per_page=25&select=id,display_name,publication_year,cited_by_count";
        List<String> filters = new ArrayList<>();
        if (q.fromYear() != null) filters.add("from_publication_date:" + q.fromYear() + "-01-01");
        if (q.toYear() != null) filters.add("to_publication_date:" + q.toYear() + "-12-31");
        if (!filters.isEmpty()) url += "&filter=" + encode(String.join(",", filters));
        if (!apiKey.isBlank()) url += "&api_key=" + encode(apiKey);
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).GET().build();
        try {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status != 200) throw new SourceFailure("OpenAlex returned HTTP " + status, status == 408 || status == 429 || status >= 500);
            return map(json, response.body());
        } catch (IOException e) { throw new SourceFailure("Could not reach OpenAlex.", true); }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SourceFailure("OpenAlex request interrupted.", false);
        }
    }

    private String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    static List<Publication> map(ObjectMapper json, String body) throws SourceFailure {
        try {
            var root = json.readTree(body);
            if (root == null || !root.path("results").isArray()) throw new SourceFailure("Invalid OpenAlex response.", false);
            var works = new ArrayList<Publication>();
            for (var node : root.path("results")) {
                String id = node.path("id").asText("");
                if (id.isBlank()) continue;
                var year = node.get("publication_year");
                works.add(new Publication(id, node.path("display_name").asText("Untitled work"),
                        year != null && year.isIntegralNumber() ? year.asInt() : null, node.path("cited_by_count").asInt(0)));
            }
            return works;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new SourceFailure("Invalid OpenAlex JSON.", false);
        }
    }
}
