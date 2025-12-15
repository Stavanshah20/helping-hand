from fastapi import FastAPI, UploadFile, File, Form
from fastapi.responses import JSONResponse
import boto3
import json
import base64
import traceback
import os

app = FastAPI()

AWS_REGION = "us-east-1"

bedrock_runtime = boto3.client(
    service_name="bedrock-runtime",
    region_name=AWS_REGION,
    aws_access_key_id="",
    aws_secret_access_key="",
)

# -----------------------------------------------------------
# /chat  - simple text chat
# -----------------------------------------------------------
@app.post("/chat")
async def chat(message: str = Form(...)):

    print("\n--- /chat endpoint called ---")
    print("User message:", message)

    body = json.dumps({
        "anthropic_version": "bedrock-2023-05-31",
        "max_tokens": 1000,
        "messages": [{"role": "user", "content": message}]
    })

    print("Request body sent to Bedrock:")
    print(body)

    try:
        response = bedrock_runtime.invoke_model(
            modelId="anthropic.claude-3-haiku-20240307-v1:0",
            body=body
        )

        raw_response = response["body"].read()
        print("Raw response from Bedrock:")
        print(raw_response)

        response_body = json.loads(raw_response)
        assistant_message = response_body["content"][0]["text"]

        print("Parsed assistant response:", assistant_message)

        return {"response": assistant_message}

    except Exception as e:
        print("ERROR in /chat:")
        print(traceback.format_exc())
        return JSONResponse(status_code=500, content={"error": str(e)})


@app.post("/describe")
async def describe_image(
    image: UploadFile = File(...),
    type: str = Form(...),
):

    print("\n--- /describe endpoint called ---")
    print("Description type:", type)
    print("Uploaded image filename:", image.filename)
    print("Uploaded image content type:", image.content_type)

    img_bytes = await image.read()
    print("Image size (bytes):", len(img_bytes))

    img_b64 = base64.b64encode(img_bytes).decode()
    print("Base64 size:", len(img_b64))

    # Prompt construction
    prompt = (
        "Provide a short, one-sentence description of this image. Give answer in natural English."
        if type.lower() == "short"
        else "Provide 2 sentence description of this image. Give answer in natural English."
    )
    body = json.dumps({
        "anthropic_version": "bedrock-2023-05-31",
        "max_tokens": 800,
        "messages": [
            {
                "role": "user",
                "content": [
                    {
                        "type": "image",
                        "source": {
                            "type": "base64",
                            "media_type": image.content_type,  # "image/jpeg", "image/png", etc.
                            "data": img_b64
                        }
                    },
                    {
                        "type": "text",
                        "text": prompt
                    }
                ]
            }
        ]
    })

    print("Request body sent to Bedrock (truncated to 500 chars):")
    print(body[:500] + " ...")

    try:
        response = bedrock_runtime.invoke_model(
            modelId="anthropic.claude-3-haiku-20240307-v1:0",
            body=body
        )

        raw_response = response["body"].read()
        print("Raw response from Bedrock:")
        print(raw_response)

        response_body = json.loads(raw_response)

        # Claude returns: content -> [ { "type": "text", "text": "..."} ]
        result = response_body["content"][0]["text"]

        print("Parsed description:", result)

        return {"type": type, "description": result}

    except Exception as e:
        print("ERROR in /describe:")
        print(traceback.format_exc())
        return JSONResponse(status_code=500, content={"error": str(e)})

# -----------------------------------------------------------
# /notifications - summarize notifications
# -----------------------------------------------------------
@app.post("/notifications")
async def summarize_notifications(data: str = Form(...)):

    print("\n--- /notifications endpoint called ---")
    print("Raw data received:", data)

    prompt = f"Summarize the following notifications: \n\n{data}. Summarize them by saying app name and not package name and give summary in natural language, Example: XYZ Messaged you asking If you had dinner, also you have a new email from ..."

    body = json.dumps({
        "anthropic_version": "bedrock-2023-05-31",
        "max_tokens": 600,
        "messages": [{"role": "user", "content": prompt}]
    })

    print("Request body sent to Bedrock:")
    print(body)

    try:
        response = bedrock_runtime.invoke_model(
            modelId="anthropic.claude-3-haiku-20240307-v1:0",
            body=body
        )

        raw_response = response["body"].read()
        print("Raw response from Bedrock:")
        print(raw_response)

        response_body = json.loads(raw_response)
        summary = response_body["content"][0]["text"]

        print("Parsed summary:", summary)

        return {"summary": summary}

    except Exception as e:
        print("ERROR in /notifications:")
        print(traceback.format_exc())
        return JSONResponse(status_code=500, content={"error": str(e)})