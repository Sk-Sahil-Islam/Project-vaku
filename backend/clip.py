from pathlib import Path
from PIL import Image
import numpy as np
import torch
from transformers import CLIPModel, CLIPProcessor

MODEL_NAME = "openai/clip-vit-base-patch32"


class CLIPService:
    def __init__(self):
        self.device = "cuda" if torch.cuda.is_available() else "cpu"
        print(f"Loading CLIP on {self.device}...")

        self.processor = CLIPProcessor.from_pretrained(MODEL_NAME)
        self.model = CLIPModel.from_pretrained(MODEL_NAME).to(self.device)
        self.model.eval()

    @torch.inference_mode()
    def encode_image(self, image: Image.Image) -> list[float]:
        image = image.convert("RGB")
        inputs = self.processor(
            images=image, return_tensors="pt"
        ).to(self.device)

        outputs = self.model.get_image_features(**inputs)

        # Compatible with different Transformers output formats
        features = (
            outputs.pooler_output
            if hasattr(outputs, "pooler_output")
            else outputs
        )

        features = torch.nn.functional.normalize(
            features.float(), p=2, dim=-1
        )
        return features[0].cpu().tolist()

    @torch.inference_mode()
    def encode_text(self, text: str) -> list[float]:
        inputs = self.processor(
            text=[text],
            padding=True,
            truncation=True,
            return_tensors="pt"
        ).to(self.device)

        outputs = self.model.get_text_features(**inputs)

        features = (
            outputs.pooler_output
            if hasattr(outputs, "pooler_output")
            else outputs
        )

        features = torch.nn.functional.normalize(
            features.float(), p=2, dim=-1
        )
        return features[0].cpu().tolist()


clip_service = CLIPService()


# Folder containing your images
IMAGE_DIR = Path("/workspaces/Project-vaku/backend/content")

# Supported image formats
EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}

# Store image paths and embeddings
image_paths = []
image_embeddings = []

# Load and encode images
for path in IMAGE_DIR.iterdir():
    if path.suffix.lower() not in EXTENSIONS:
        continue

    try:
        with Image.open(path) as img:
            image = img.convert("RGB")
            embedding = clip_service.encode_image(image)

        image_paths.append(path)
        image_embeddings.append(embedding)

    except Exception as e:
        print(f"Skipping {path.name}: {e}")

# Convert embeddings to a NumPy matrix
image_embeddings = np.asarray(
    image_embeddings, dtype=np.float32
)

print("Images indexed:", len(image_paths))
print("Embedding matrix shape:", image_embeddings.shape)

def search_images(query, top_k=5):
    if len(image_paths) == 0:
        print("No images have been indexed.")
        return []

    # Encode the text query
    text_embedding = np.asarray(
        clip_service.encode_text(query),
        dtype=np.float32
    )

    # Both image and text vectors are normalized,
    # so dot product equals cosine similarity.
    scores = image_embeddings @ text_embedding

    # Sort by highest similarity
    top_indices = np.argsort(scores)[::-1][:top_k]

    results = []

    for idx in top_indices:
        results.append({
            "path": str(image_paths[idx]),
            "score": float(scores[idx])
        })

    return results

print(search_images("haystack"))