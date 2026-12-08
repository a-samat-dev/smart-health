"""The kinds of files a document's pages can be, read from their first bytes."""

PDF = "application/pdf"
JPEG = "image/jpeg"
PNG = "image/png"


def content_type(content: bytes) -> str | None:
    """The type of a PDF, JPEG or PNG file, whatever the client said it was; None for anything else."""
    if content.startswith(b"%PDF-"):
        return PDF
    if content.startswith(b"\xff\xd8\xff"):
        return JPEG
    if content.startswith(b"\x89PNG\r\n\x1a\n"):
        return PNG
    return None
