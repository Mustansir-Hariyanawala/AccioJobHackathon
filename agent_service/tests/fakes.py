"""In-memory stand-ins that follow the Spring services' rules."""
import httpx


def http_error(status: int) -> httpx.HTTPStatusError:
    request = httpx.Request("POST", "http://backend")
    return httpx.HTTPStatusError("fake", request=request, response=httpx.Response(status, request=request))


class FakeBackend:
    def __init__(self):
        self.conversation = {"id": "c1", "awb": "A1", "status": "ACTIVE", "ownerType": "AI",
                             "customerOptedOut": False, "reminderSent": False, "language": "en"}
        self.messages, self.actions, self.failures = [], [], []

    async def create_conversation(self, awb, language):
        return dict(self.conversation)

    async def get_conversation(self, cid):
        return dict(self.conversation)

    async def get_messages(self, cid):
        return list(self.messages)

    async def add_message(self, cid, sender, content, language):
        c = self.conversation
        if c["status"] != "ACTIVE" or (sender == "AI" and c["ownerType"] == "HUMAN"):
            raise http_error(409)
        self.messages.append({"sender": sender, "content": content})
        if sender == "CUSTOMER" and content.upper() == "STOP":
            c.update(status="RESOLVED", customerOptedOut=True)

    async def send_reminder(self, cid, content, language):
        self.conversation["reminderSent"] = True
        self.messages.append({"sender": "AI", "content": content})

    async def takeover(self, cid):
        self.conversation["ownerType"] = "HUMAN"

    async def resolve(self, cid):
        self.conversation["status"] = "RESOLVED"

    async def execute_action(self, awb, action):
        self.actions.append(action)
        if self.failures:
            raise http_error(self.failures.pop(0))
        if action["action"] == "OPT_OUT":
            self.conversation["customerOptedOut"] = True
        return {"status": "SUCCEEDED"}

    async def sync_open_ndrs(self):
        pass


class FakeTms:
    def __init__(self, reason, language="en", city="Mumbai", bad_pincodes=()):
        self.reason, self.language, self.city, self.bad = reason, language, city, set(bad_pincodes)

    async def get_ndr(self, awb, key):
        return {"reason_code": self.reason, "brand": "Plum", "address": {"city": self.city},
                "customer": {"name": "Asha Rao", "preferred_language": self.language}}

    async def pincode_ok(self, pincode, key):
        return pincode not in self.bad
