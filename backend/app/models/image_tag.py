from sqlalchemy import JSON, BigInteger, ForeignKey, Index, String
from sqlalchemy.orm import Mapped, mapped_column

from app.db.database import Base


class ImageTag(Base):
    """The tags of one photo of one user. A photo is identified by its SHA-256 (same value as Qdrant's sha_id).

    A record with an empty tag list is kept on purpose: it tells the user's other phones that the tags were removed.
    """

    __tablename__ = "image_tags"

    user_id: Mapped[str] = mapped_column(
        String(36),
        ForeignKey("users.id", ondelete="CASCADE"),
        primary_key=True,
    )
    sha_id: Mapped[str] = mapped_column(String(64), primary_key=True)

    tags: Mapped[list] = mapped_column(JSON, nullable=False, default=list)

    # When the tags were last edited, epoch ms, set by the server. Decides which record survives a rehash.
    updated_at: Mapped[int] = mapped_column(BigInteger, nullable=False)

    # When the SERVER last changed this record, epoch ms. Decides what ?since= returns, and is sent as the version.
    modified_at: Mapped[int] = mapped_column(BigInteger, nullable=False)

    __table_args__ = (
        Index("ix_image_tags_user_modified", "user_id", "modified_at"),
    )