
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

    @torch.inference_mode()
    def encode_image(self, image: Image.Image) -> list[float]:
        image = image.convert("RGB")
        inputs = self.processor(
            images=image,
            return_tensors="pt",
        ).to(self.device)

        outputs = self.model.get_image_features(**inputs)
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
            return_tensors="pt",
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
