import requests

url = "https://refactored-robot-v6v9p7657wg5f6xvx-8000.app.github.dev/auth/register"

json = {
    'email': 'abdc@gmail.com',
    'password': '123sssfda'
}

response = requests.post(url, json=json)

print(response.json())
# import requests
# from pathlib import Path

# API_BASE_URL = "https://refactored-robot-v6v9p7657wg5f6xvx-8000.app.github.dev/register"
# access_token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiI5MTkzNzJlYy1iYTk4LTQxYjYtYTY3Ny0wNDY4ODU5YmY0ZDkiLCJ0eXBlIjoiYWNjZXNzIiwianRpIjoiMTkzZDI5MjUtZDZkMy00YTBhLWE2NmUtMDliY2M3YzQ2NTIwIiwiaWF0IjoxNzkyMzQ2NTAyLCJleHAiOjE3OTIzNDY1NjJ9.o1SxgaMcDCdBXfJx1_mMbu-KSvKynRSFNVicKdGENVc"

# IMAGE_DIR = Path("/workspaces/Project-vaku/backend/content")
# EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}

# # Find all images in /content
# image_paths = [
#     path for path in IMAGE_DIR.iterdir()
#     if path.is_file() and path.suffix.lower() in EXTENSIONS
# ]

# print(f"Found {len(image_paths)} images")

# if not image_paths:
#     print("No images found in /content")

# else:
#     url = f"{API_BASE_URL.rstrip('/')}/api/v1/images/upload"

#     headers = {
#         "access_token": f"{access_token}"
#     }

#     files = []
#     try:
#         # Multipart field name must be 'files', matching FastAPI.
#         for path in image_paths:
#             file_handle = open(path, "rb")
#             files.append(
#                 ("files", (path.name, file_handle, "application/octet-stream"))
#             )

#         response = requests.post(
#             url,
#             headers=headers,
#             files=files,
#             timeout=300,
#         )

#         print("Status:", response.status_code)
#         print(response.text)

#         response.raise_for_status()

#     finally:
#         for _, (_, file_handle, _) in files:
#             file_handle.close()