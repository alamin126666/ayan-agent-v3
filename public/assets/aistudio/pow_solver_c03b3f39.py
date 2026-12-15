"""
pow_solver.py — DeepSeekHashV1 Proof-of-Work solver

Verified against a real HAR capture (challenge + the answer the browser sent).

Algorithm:
  prefix = f"{salt}_{expire_at}_"
  find n in [0, difficulty) such that
      DeepSeekHashV1(prefix + str(n)) == challenge (hex)
  DeepSeekHashV1 = SHA3-256 where Keccak-f[1600] runs 23 rounds
                   (the very first round is skipped).

Uses numpy to test all candidates in a vectorised way (~1s).
Falls back to a slow pure-Python loop if numpy is not installed.
"""

import base64
import json
import logging

logger = logging.getLogger(__name__)

_RC = [
    0x0000000000000001, 0x0000000000008082, 0x800000000000808A, 0x8000000080008000,
    0x000000000000808B, 0x0000000080000001, 0x8000000080008081, 0x8000000000008009,
    0x000000000000008A, 0x0000000000000088, 0x0000000080008009, 0x000000008000000A,
    0x000000008000808B, 0x800000000000008B, 0x8000000000008089, 0x8000000000008003,
    0x8000000000008002, 0x8000000000000080, 0x000000000000800A, 0x800000008000000A,
    0x8000000080008081, 0x8000000000008080, 0x0000000080000001, 0x8000000080008008,
]
_RC23 = _RC[1:]                      # skip the first round

# rotation offsets, indexed [x + 5*y]
_ROT = [
    0, 1, 62, 28, 27,
    36, 44, 6, 55, 20,
    3, 10, 43, 25, 39,
    41, 45, 15, 21, 8,
    18, 2, 61, 56, 14,
]

_RATE = 136  # SHA3-256 rate in bytes


# ──────────────────────────────────────────────────────────────
# numpy (fast) implementation
# ──────────────────────────────────────────────────────────────
def _solve_numpy(challenge_hex: str, prefix: bytes, difficulty: int):
    import numpy as np

    U = np.uint64

    def rol(a, n):
        if n == 0:
            return a
        return (a << U(n)) | (a >> U(64 - n))

    target = np.frombuffer(bytes.fromhex(challenge_hex)[:32], dtype="<u8")

    for length in range(1, len(str(max(difficulty - 1, 0))) + 1):
        lo = 0 if length == 1 else 10 ** (length - 1)
        hi = min(10 ** length, difficulty)
        if lo >= hi:
            continue
        nums = np.arange(lo, hi, dtype=np.int64)
        n = len(nums)

        # build padded SHA3 blocks: prefix | digits | 0x06 | 0... | 0x80
        msg_len = len(prefix) + length
        if msg_len + 1 > _RATE:
            raise ValueError("message too long for single block")
        block = np.zeros((n, _RATE), dtype=np.uint8)
        block[:, : len(prefix)] = np.frombuffer(prefix, dtype=np.uint8)
        tmp = nums.copy()
        for pos in range(length - 1, -1, -1):
            block[:, len(prefix) + pos] = (tmp % 10 + 48).astype(np.uint8)
            tmp //= 10
        block[:, msg_len] = 0x06
        block[:, _RATE - 1] |= 0x80

        lanes = block.view("<u8")                   # shape (n, 17)
        A = [lanes[:, i].copy() if i < 17 else np.zeros(n, dtype=np.uint64)
             for i in range(25)]

        for rc in _RC23:
            C = [A[x] ^ A[x + 5] ^ A[x + 10] ^ A[x + 15] ^ A[x + 20] for x in range(5)]
            D = [C[(x - 1) % 5] ^ rol(C[(x + 1) % 5], 1) for x in range(5)]
            for i in range(25):
                A[i] = A[i] ^ D[i % 5]
            B = [None] * 25
            for x in range(5):
                for y in range(5):
                    B[y + 5 * ((2 * x + 3 * y) % 5)] = rol(A[x + 5 * y], _ROT[x + 5 * y])
            for y in range(5):
                for x in range(5):
                    A[x + 5 * y] = B[x + 5 * y] ^ ((~B[(x + 1) % 5 + 5 * y]) & B[(x + 2) % 5 + 5 * y])
            A[0] = A[0] ^ U(rc)

        match = (A[0] == target[0]) & (A[1] == target[1]) & (A[2] == target[2]) & (A[3] == target[3])
        idx = np.flatnonzero(match)
        if idx.size:
            return int(nums[idx[0]])
    return None


# ──────────────────────────────────────────────────────────────
# pure-python fallback (slow)
# ──────────────────────────────────────────────────────────────
_M = (1 << 64) - 1


def _rol(x, n):
    n %= 64
    return ((x << n) | (x >> (64 - n))) & _M if n else x


def _keccak23(A):
    for rc in _RC23:
        C = [A[x] ^ A[x + 5] ^ A[x + 10] ^ A[x + 15] ^ A[x + 20] for x in range(5)]
        D = [C[(x - 1) % 5] ^ _rol(C[(x + 1) % 5], 1) for x in range(5)]
        A = [A[i] ^ D[i % 5] for i in range(25)]
        B = [0] * 25
        for x in range(5):
            for y in range(5):
                B[y + 5 * ((2 * x + 3 * y) % 5)] = _rol(A[x + 5 * y], _ROT[x + 5 * y])
        A = [B[x + 5 * y] ^ ((~B[(x + 1) % 5 + 5 * y]) & B[(x + 2) % 5 + 5 * y])
             for y in range(5) for x in range(5)]
        A[0] ^= rc
    return A


def _hash_py(data: bytes) -> bytes:
    p = bytearray(data)
    p.append(0x06)
    while len(p) % _RATE:
        p.append(0)
    p[-1] |= 0x80
    A = [0] * 25
    for off in range(0, len(p), _RATE):
        blk = p[off:off + _RATE]
        for i in range(_RATE // 8):
            A[i] ^= int.from_bytes(blk[8 * i:8 * i + 8], "little")
        A = _keccak23(A)
    return b"".join(A[i].to_bytes(8, "little") for i in range(4))


def _solve_python(challenge_hex: str, prefix: bytes, difficulty: int):
    target = bytes.fromhex(challenge_hex)
    for n in range(difficulty):
        if _hash_py(prefix + str(n).encode()) == target:
            return n
    return None


# ──────────────────────────────────────────────────────────────
# public API
# ──────────────────────────────────────────────────────────────
def solve_pow(challenge: str, salt: str, expire_at, difficulty: int) -> int:
    """Return the answer n (raises RuntimeError if none found)."""
    prefix = f"{salt}_{expire_at}_".encode()
    try:
        import numpy  # noqa: F401
        answer = _solve_numpy(challenge, prefix, difficulty)
    except ImportError:
        logger.warning("numpy not installed — using slow pure-Python PoW solver")
        answer = _solve_python(challenge, prefix, difficulty)
    if answer is None:
        raise RuntimeError("PoW: no answer found in range")
    return answer


def build_pow_response(challenge_data: dict, answer: int) -> str:
    """Build the base64 x-ds-pow-response header value."""
    payload = {
        "algorithm":   challenge_data["algorithm"],
        "challenge":   challenge_data["challenge"],
        "salt":        challenge_data["salt"],
        "answer":      answer,
        "signature":   challenge_data["signature"],
        "target_path": challenge_data["target_path"],
    }
    return base64.b64encode(
        json.dumps(payload, separators=(",", ":")).encode()
    ).decode()
