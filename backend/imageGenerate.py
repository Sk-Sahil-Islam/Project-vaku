import requests
import os

dir = "/workspaces/Project-vaku/backend/content/"
image_ids = [
    10,  # Nature
    20,
    30,
    40,
    50,
    60,
    100,
    200,
    250,
    300
]

for image_id in image_ids:
    url = f"https://picsum.photos/id/{image_id}/600/400"
    response = requests.get(url, timeout=30)

    if response.status_code == 200:
        file_path = os.path.join(
            dir, f"image_{image_id}.jpg"
        )

        with open(file_path, "wb") as f:
            f.write(response.content)

        print(f"Downloaded: image_{image_id}.jpg")
    else:
        print(f"Failed to download image ID {image_id}")