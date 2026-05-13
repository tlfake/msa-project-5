#!/usr/bin/env python3

import argparse
import json
import secrets
import sys
import urllib.error
import urllib.request


def build_traceparent():
    trace_id = secrets.token_hex(16)
    span_id = secrets.token_hex(8)
    return trace_id, span_id, f"00-{trace_id}-{span_id}-01"


def main():
    parser = argparse.ArgumentParser(description="Trigger Spring Batch import job through HTTP API.")
    parser.add_argument(
        "--url",
        default="http://localhost:18080/api/batch/import-products",
        help="Batch API endpoint.",
    )
    args = parser.parse_args()

    trace_id, span_id, traceparent = build_traceparent()
    request = urllib.request.Request(
        args.url,
        data=b"{}",
        method="POST",
        headers={
            "Content-Type": "application/json",
            "traceparent": traceparent,
            "X-Client-Name": "task6-trigger-client",
        },
    )

    print(json.dumps({
        "event": "client_batch_trigger_started",
        "url": args.url,
        "trace_id": trace_id,
        "span_id": span_id,
        "traceparent": traceparent,
    }, indent=2))

    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            body = response.read().decode("utf-8")
            print(json.dumps({
                "event": "client_batch_trigger_finished",
                "status": response.status,
                "response": json.loads(body),
            }, indent=2))
    except urllib.error.HTTPError as exc:
        print(exc.read().decode("utf-8"), file=sys.stderr)
        raise


if __name__ == "__main__":
    main()
