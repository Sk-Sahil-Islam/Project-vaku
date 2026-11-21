import threading

import torch
from PIL import Image
from transformers import CLIPModel, CLIPProcessor

MODEL_NAME = "openai/clip-vit-base-patch32"


class CLIPService:
    def __init__(self):
        self.device = "cuda" if torch.cuda.is_available() else "cpu"
        print(f"Loading CLIP on {self.device}...")

        self.processor = CLIPProcessor.from_pretrained(MODEL_NAME)
        self.model = CLIPModel.from_pretrained(MODEL_NAME).to(
            self.device
        )
        self.model.eval()

    @staticmethod
    def _normalized(outputs) -> torch.Tensor:
        features = (
            outputs.pooler_output
            if hasattr(outputs, "pooler_output")
            else outputs
        )
        return torch.nn.functional.normalize(
            features.float(), p=2, dim=-1
        )

    @torch.inference_mode()
    def encode_images(
        self, images: list[Image.Image]
    ) -> list[list[float]]:
        """Encode several images in ONE forward pass.

        Batching amortises per-call overhead and is much faster than
        calling the model once per image (especially on GPU).
        """
        if not images:
            return []

        rgb_images = [image.convert("RGB") for image in images]
        inputs = self.processor(
            images=rgb_images,
            return_tensors="pt",
        ).to(self.device)

        outputs = self.model.get_image_features(**inputs)
        return self._normalized(outputs).cpu().tolist()

    def encode_image(self, image: Image.Image) -> list[float]:
        return self.encode_images([image])[0]

    @torch.inference_mode()
    def encode_text(self, text: str) -> list[float]:
        inputs = self.processor(
            text=[text],
            padding=True,
            truncation=True,
            return_tensors="pt",
        ).to(self.device)

        outputs = self.model.get_text_features(**inputs)
        return self._normalized(outputs)[0].cpu().tolist()


_service: CLIPService | None = None
_service_lock = threading.Lock()


def get_clip_service() -> CLIPService:
    """The shared model, loaded the first time it is needed (importing this module stays cheap and side-effect free)."""
    global _service
    if _service is None:
        with _service_lock:
            if _service is None:
                _service = CLIPService()
    return _service