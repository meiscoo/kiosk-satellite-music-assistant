"""Live aiosendspin 14.0.0 peer for SendSpinLiveInteropTest (the version Music Assistant 2.11 pins).

Drives the real server API the way MA does: pair the client with its token
(initiate_pairing / PAIRING_PSK), stream PCM, then drop the connection from the
server side (as an MA restart does) and require the client to come back already
paired (long-term PSK, no second pairing) and receive audio again.

Prints one status word per line on stdout: READY <port>, PAIRED, DROPPED,
REPAIRED_LONG_TERM, DONE. Exit 0 on success.

dev_server14.py is upstream SendspinDroid's ci/conformance/dev_server.py with
one import shimmed (ConnectionReason, dropped in aiosendspin 14).
"""
from __future__ import annotations

import asyncio
import logging
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import dev_server14 as d  # noqa: E402
from aiosendspin.noise.pairing_token import decode_psk_token  # noqa: E402
from aiosendspin.noise.trust_store import PskCategory  # noqa: E402


def say(word: str) -> None:
    print(word, flush=True)


async def wait_for(predicate, timeout: float, what: str):
    deadline = asyncio.get_running_loop().time() + timeout
    while asyncio.get_running_loop().time() < deadline:
        value = predicate()
        if value:
            return value
        await asyncio.sleep(0.2)
    raise TimeoutError(what)


async def main(port: int, token_file: Path) -> int:
    state = Path(tempfile.mkdtemp(prefix="ss14-"))
    args = d.build_parser().parse_args(["--port", str(port), "--host", "127.0.0.1", "--state-dir", str(state)])
    server = d.DevServer(args)
    await server.start()
    srv = server._server
    say(f"READY {port}")
    async def trace():
        while True:
            for c in list(srv.clients):
                sec = c.connection_security
                logging.info("trace %s connected=%s paired=%s psk=%s roles=%s", c.client_id[:8], c.is_connected,
                             c.is_paired, getattr(sec, "psk_category", None), c.active_role_ids)
            await asyncio.sleep(1.0)
    tracer = asyncio.create_task(trace())
    try:
        await wait_for(token_file.exists, 30, "token file")
        client_id = decode_psk_token(token_file.read_text().strip()).client_id
        await wait_for(lambda: (c := srv.get_client(client_id)) is not None and c.is_connected, 20, "client connect")
        logging.info("pairing %s with its token", client_id)
        await srv.initiate_pairing(client_id, d.PairingAttempt(d.PairMethod.PAIRING_PSK,
            pairing_psk=decode_psk_token(token_file.read_text().strip()).pairing_psk, client_id=client_id))

        def paired_player():
            c = srv.get_client(client_id)
            if c is None or not c.is_connected or not c.is_paired:
                return None
            sec = c.connection_security
            if sec is None or sec.psk_category is not PskCategory.LONG_TERM:
                return None
            return c if any(r.startswith("player@") for r in c.active_role_ids) else None

        await wait_for(paired_player, 20, "paired player role")
        # Music Assistant's is_web_player heuristic (needed by sendspin/pair_web_player).
        product = srv.get_client(client_id).info.device_info.product_name
        if product != "Mobile Application":
            raise AssertionError(f"product_name {product!r} would not be an MA app player")
        say("PAIRED")
        await server.play_test_audio(1.5)

        c = paired_player()
        await c.connection.disconnect(retry_connection=False)
        await wait_for(lambda: not srv.get_client(client_id).is_connected, 10, "drop")
        say("DROPPED")

        await wait_for(paired_player, 30, "reconnect paired with long-term PSK")
        say("REPAIRED_LONG_TERM")
        await server.play_test_audio(1.5)
        say("DONE")
        return 0
    finally:
        tracer.cancel()
        await server.close()


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, stream=sys.stderr)
    sys.exit(asyncio.run(main(int(sys.argv[1]), Path(sys.argv[2]))))
