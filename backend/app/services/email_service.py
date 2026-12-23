import logging
import smtplib
from email.message import EmailMessage

from app.core.config import settings

logger = logging.getLogger(__name__)


def send_password_reset_email(to_email: str, code: str) -> None:
    """Send the reset code. Meant to run as a FastAPI background task, so it
    must never raise into the request."""
    minutes = settings.PASSWORD_RESET_CODE_EXPIRE_MINUTES
    if not settings.SMTP_HOST:
        # Development fallback: no SMTP configured, so show the code in the log.
        logger.warning(
            "SMTP is not configured. Password reset code for %s: %s",
            to_email,
            code,
        )
        return

    message = EmailMessage()
    message["Subject"] = "Your Vaku password reset code"
    message["From"] = settings.SMTP_FROM or settings.SMTP_USERNAME
    message["To"] = to_email
    message.set_content(
        f"Your Vaku password reset code is {code}.\n\n"
        f"It expires in {minutes} minutes. If you did not ask to reset your "
        "password, you can ignore this email."
    )

    try:
        with smtplib.SMTP(settings.SMTP_HOST, settings.SMTP_PORT, timeout=15) as smtp:
            smtp.starttls()
            if settings.SMTP_USERNAME:
                smtp.login(settings.SMTP_USERNAME, settings.SMTP_PASSWORD)
            smtp.send_message(message)
    except Exception:
        logger.exception("Could not send password reset email to %s", to_email)

def send_verification_email(to_email: str, code: str) -> None:
    """Send the sign-up code. A background task, so it never raises into the request."""
    minutes = settings.PASSWORD_RESET_CODE_EXPIRE_MINUTES
    if not settings.SMTP_HOST:
        logger.warning("SMTP is not configured. Verification code for %s: %s", to_email, code)
        return

    message = EmailMessage()
    message["Subject"] = "Verify your Vaku email"
    message["From"] = settings.SMTP_FROM or settings.SMTP_USERNAME
    message["To"] = to_email
    message.set_content(
        f"Your Vaku verification code is {code}.\n\n"
        f"It expires in {minutes} minutes. If you did not create a Vaku account, "
        "you can ignore this email."
    )

    try:
        with smtplib.SMTP(settings.SMTP_HOST, settings.SMTP_PORT, timeout=15) as smtp:
            smtp.starttls()
            if settings.SMTP_USERNAME:
                smtp.login(settings.SMTP_USERNAME, settings.SMTP_PASSWORD)
            smtp.send_message(message)
    except Exception:
        logger.exception("Could not send verification email to %s", to_email)
