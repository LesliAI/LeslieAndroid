export default {
  async fetch(request, env) {
    if (request.method !== "POST") {
      return new Response("Method not allowed", {
        status: 405
      });
    }

    const url = new URL(request.url);

    if (url.pathname !== "/v1/chat/completions") {
      return new Response("Not found", {
        status: 404
      });
    }

    if (!request.headers.get("content-type")?.includes("application/json")) {
      return new Response("JSON required", {
        status: 415
      });
    }

    if (!env.GROQ_API_KEY) {
      return new Response("Server not configured", {
        status: 503
      });
    }

    const raw = await request.text();

    if (raw.length > 20000) {
      return new Response("Request too large", {
        status: 413
      });
    }

    let body;

    try {
      body = JSON.parse(raw);
    } catch {
      return new Response("Invalid JSON", {
        status: 400
      });
    }

    if (!Array.isArray(body.messages) || body.messages.length > 30) {
      return new Response("Invalid messages", {
        status: 400
      });
    }

    const response = await fetch(
      "https://api.groq.com/openai/v1/chat/completions",
      {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${env.GROQ_API_KEY}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify(body)
      }
    );

    return new Response(response.body, {
      status: response.status,
      headers: {
        "Content-Type": "application/json"
      }
    });
  }
};
