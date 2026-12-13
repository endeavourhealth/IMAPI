package org.endeavourhealth.imapi.dataaccess;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.endeavourhealth.imapi.model.set.SetName;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class LLMSetNamer {
	private static final ObjectMapper MAPPER = new ObjectMapper();
  private static String DEFAULT_MODEL="Qwen4-35B-A3B-NVFP4";


	public static SetName generateSetName(String setId,String prompt) throws Exception {
		String model = DEFAULT_MODEL;
    String jsonPrompt = MAPPER.writeValueAsString(prompt);
    String apiUrl = System.getenv("LLM_BASE_URL");
		String context =
        "You are an expert at naming and describing concept sets. "+
				"Return only valid JSON with exactly two fields: name and description. "+
				"The name must be concise, meaningful, Title Case and between 2 and 10 words." +
				"The description must be one or two sentences describing the scope of the set. "+
				"Do not include markdown or additional fields.";
		String jsonContext= MAPPER.writeValueAsString(context);

		String json = """
        {
            "model": "%s",
            "messages": [
                {
                    "role": "system",
                    "content": %s
                },
                {
                    "role": "user",
                    "content": %s
                }
            ],
            "temperature": 0.7,
            "max_tokens": 500,
            "stream": false
        }
        """.formatted(model,jsonContext,jsonPrompt);

		try (HttpClient client = HttpClient.newHttpClient()) {
			HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(apiUrl))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json))
				.build();
			HttpResponse<String> response;
			SetName setName= null;
			for (int tries=0; tries<3; tries++) {
				response =
					client.send(
						request,
						HttpResponse.BodyHandlers.ofString()
					);
				JsonNode result = MAPPER.readTree(response.body());


				String content = result.path("choices")
					.path(0)
					.path("message")
					.path("content")
					.asText(null);

				if (content == null || content.isBlank()) {
					Thread.sleep(3000);
					continue;
				}


				// Deserialize JSON into SetName record
				try {
					setName = MAPPER.readValue(content, SetName.class);
				} catch (Exception e) {
					System.err.println("Failed to parse JSON: " + content);
					Thread.sleep(3000);
					continue;
				}

				// Basic validation
				if (setName.name() == null || setName.name().isBlank()) {
					Thread.sleep(3000);
					continue;
				}

				else if (setName.description() == null ||
					setName.description().isBlank()) {
					Thread.sleep(3000);
					continue;
				}
				else break;
			}
			return setName;
		}
	}
}
