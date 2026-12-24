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

    if (!env.GROQ_API_KEY) {
      return new Response("Server is not configured", {
        status: 503
      });
    }

    const body = await request.text();

    const response = await fetch(
      "https://api.groq.com/openai/v1/chat/completions",
      {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${env.GROQ_API_KEY}`,
          "Content-Type": "application/json"
        },
        body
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
