from datetime import date, datetime, timedelta
from zoneinfo import ZoneInfo

IST = ZoneInfo("Asia/Kolkata")


def valid_reattempt_dates(today: date | None = None) -> list[date]:
    """Today to 3 days ahead in IST, never Sunday."""
    today = today or datetime.now(IST).date()
    days = (today + timedelta(days=n) for n in range(4))
    return [d for d in days if d.weekday() != 6]
