import math

from fastapi.testclient import TestClient

from app import main


class FakeEncoder:
    dimension = 3

    def encode(self, sentences):
        out = []
        for s in sentences:
            v = [float(len(s)), float(s.count(" ") + 1), 1.0]
            norm = math.sqrt(sum(x * x for x in v))
            out.append([x / norm for x in v])
        return out


def client():
    main.set_encoder(FakeEncoder())
    return TestClient(main.app)


def test_health():
    assert client().get("/health").json()["status"] == "ok"


def test_embed_returns_one_normalised_vector_per_sentence():
    res = client().post("/embed", json={"sentences": ["Green plants use light.", "Water boils."]})
    assert res.status_code == 200
    body = res.json()
    assert body["dimension"] == 3
    assert len(body["vectors"]) == 2
    for v in body["vectors"]:
        assert math.isclose(sum(x * x for x in v), 1.0, rel_tol=1e-6)


def test_rejects_empty_list():
    assert client().post("/embed", json={"sentences": []}).status_code == 422
