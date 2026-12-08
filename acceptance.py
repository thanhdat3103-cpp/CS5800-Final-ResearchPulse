"""Run against the local API, worker and RabbitMQ. Requires Python 3.9+."""
import argparse
import json
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen


def call(url, data=None):
    payload = None if data is None else json.dumps(data).encode()
    request = Request(url, data=payload, headers={"Content-Type": "application/json"})
    try:
        with urlopen(request, timeout=10) as response:
            return response.status, json.load(response)
    except HTTPError as error:
        return error.code, error.read().decode()


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


def completed(base, request):
    code, accepted = call(base + "/api/searches", request)
    check(code == 202, f"POST returned {code}: {accepted}")
    job = accepted["id"]
    for _ in range(100):
        code, result = call(f"{base}/api/searches/{job}")
        check(code == 200, f"Job lookup returned {code}")
        if result["status"] == "COMPLETED":
            return result
        check(result["status"] == "QUEUED", f"Job {job}: {result}")
        time.sleep(1)
    raise RuntimeError(f"Job {job} is still pending. Check the worker and broker.")


def run(base, mode):
    code, _ = call(base + "/api/searches", {"topic": " "})
    check(code == 400, "Blank topic should return HTTP 400")
    result = completed(base, {"topic": "graph coloring"})
    check(result["source"] == mode, f"Worker used {result['source']}, expected {mode}")
    works = result["analysis"]["publications"]
    ids = [p["id"] for p in works]
    years = result["analysis"]["years"]
    check(len(set(ids)) == len(ids) == sum(years.values()), "Duplicate or missing works")
    if mode == "fixture":
        check(ids == ["fixture:W01", "fixture:W02", "fixture:W03"], "Wrong order")
        check(years == {"2022": 1, "2024": 1, "unknown": 1}, "Wrong histogram")
        filtered = completed(base, {"topic": "graph coloring", "fromYear": 2023, "rank": "RECENT", "report": "DISCOVERY"})
        check(len(filtered["analysis"]["publications"]) == 1, "Year filter failed")
    else:
        check(bool(ids) and all(i.startswith("https://openalex.org/W") for i in ids), "Expected live OpenAlex work IDs")
    print(f"PASS {mode} | HTTP 202 to COMPLETED | job {result['id']} | {len(ids)} unique works | {ids[0]}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="http://127.0.0.1:8081")
    parser.add_argument("--mode", choices=["fixture", "live"], default="fixture")
    args = parser.parse_args()
    run(args.base.rstrip("/"), args.mode)
