import logging

import httpx

from app.core.config import settings

logger = logging.getLogger(__name__)

BREVO_SEND_URL = "https://api.brevo.com/v3/smtp/email"


def _send_email(to_email: str, subject: str, text: str) -> None:
    """Send one plain-text email through Brevo's HTTP API. Never raises."""
    try:
        response = httpx.post(
            BREVO_SEND_URL,
            headers={"api-key": settings.BREVO_API_KEY},
            json={
                "sender": {
                    "email": settings.BREVO_SENDER_EMAIL,
                    "name": settings.BREVO_SENDER_NAME,
                },
                "to": [{"email": to_email}],
                "subject": subject,
                "textContent": text,
            },
            timeout=15,
        )
        if response.is_error:
            # Brevo explains the problem in the body (bad key, unverified sender, ...).
            logger.error(
                "Brevo rejected '%s' for %s: %s %s",
                subject,
                to_email,
                response.status_code,
                response.text,
            )
    except Exception:
        logger.exception("Could not send '%s' to %s", subject, to_email)


def send_password_reset_email(to_email: str, code: str) -> None:
    """Send the reset code. Meant to run as a FastAPI background task, so it
    must never raise into the request."""
    minutes = settings.PASSWORD_RESET_CODE_EXPIRE_MINUTES
    if not settings.BREVO_API_KEY:
        # Development fallback: no Brevo key, so show the code in the log.
        logger.warning(
            "Brevo is not configured. Password reset code for %s: %s",
            to_email,
            code,
        )
        return

    _send_email(
        to_email,
        "Your Vaku password reset code",
        f"Your Vaku password reset code is {code}.\n\n"
        f"It expires in {minutes} minutes. If you did not ask to reset your "
        "password, you can ignore this email.",
    )

<<<<<<< HEAD
=======
    try:
        with smtplib.SMTP(settings.SMTP_HOST, settings.SMTP_PORT, timeout=15) as smtp:
            smtp.starttls()
            if settings.SMTP_USERNAME:
                smtp.login(settings.SMTP_USERNAME, settings.SMTP_PASSWORD)
            smtp.send_message(message)
    except Exception:
        logger.exception("Could not send password reset email to %s", to_email)
>>>>>>> 52ffadc6f8061c5860c63d45d69a657d3d57cb03

def send_verification_email(to_email: str, code: str) -> None:
    """Send the sign-up code. A background task, so it never raises into the request."""
    minutes = settings.PASSWORD_RESET_CODE_EXPIRE_MINUTES
<<<<<<< HEAD
    if not settings.BREVO_API_KEY:
        logger.warning("Brevo is not configured. Verification code for %s: %s", to_email, code)
        return

    _send_email(
        to_email,
        "Verify your Vaku email",
        f"Your Vaku verification code is {code}.\n\n"
        f"It expires in {minutes} minutes. If you did not create a Vaku account, "
        "you can ignore this email.",
    )
=======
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
>>>>>>> 52ffadc6f8061c5860c63d45d69a657d3d57cb03
