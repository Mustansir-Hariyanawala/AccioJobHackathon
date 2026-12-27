import re

PHONE = re.compile(r"(?<![\w])(?:\+?91[\s-]?)?[6-9]\d{4}[\s-]?\d{5}(?![\w])")
EMAIL = re.compile(r"[\w.+-]+@[\w-]+\.[\w.-]+")


def mask(text: str, names: tuple[str, ...] = ()) -> str:
    """Use on everything sent to the LLM or written to logs."""
    text = EMAIL.sub("[EMAIL]", PHONE.sub("[PHONE]", text))
    for name in names:
        for part in filter(lambda p: len(p) > 2, name.split()):
            text = re.sub(rf"\b{re.escape(part)}\b", "[NAME]", text, flags=re.IGNORECASE)
    return text
