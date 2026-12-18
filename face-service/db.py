import sqlite3
import json
import os
import threading
import numpy as np

DB_PATH = os.environ.get("FACE_DB_PATH") or os.path.join(os.path.dirname(__file__), "face_service.db")
_db_lock = threading.Lock()
_initialized = False


def get_db_connection():
    parent = os.path.dirname(os.path.abspath(DB_PATH))
    if parent:
        os.makedirs(parent, exist_ok=True)
    conn = sqlite3.connect(DB_PATH, timeout=30.0, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    return conn


def init_db():
    global _initialized
    with _db_lock:
        conn = get_db_connection()
        try:
            cursor = conn.cursor()
            cursor.execute("PRAGMA journal_mode=WAL")
            cursor.execute("""
                CREATE TABLE IF NOT EXISTS face_embeddings (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    face_id TEXT NOT NULL,
                    embedding TEXT NOT NULL,
                    appearance_tag TEXT DEFAULT 'standard',
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
            """)
            cursor.execute("PRAGMA table_info(face_embeddings)")
            cols = [row[1] for row in cursor.fetchall()]
            if 'appearance_tag' not in cols:
                cursor.execute("ALTER TABLE face_embeddings ADD COLUMN appearance_tag TEXT DEFAULT 'standard'")

            cursor.execute("CREATE INDEX IF NOT EXISTS idx_face_embeddings_face_id ON face_embeddings (face_id)")
            conn.commit()
            _initialized = True
        finally:
            conn.close()


def _ensure_initialized():
    if not _initialized:
        init_db()


def save_embedding(face_id: str, embedding: np.ndarray, appearance_tag: str = 'standard'):
    """
    Saves an embedding. Supports multiple embeddings per face_id (e.g. clean-shaven, beard, glasses).
    """
    _ensure_initialized()
    emb_list = embedding.flatten().tolist()
    with _db_lock:
        conn = get_db_connection()
        try:
            cursor = conn.cursor()
            cursor.execute(
                "INSERT INTO face_embeddings (face_id, embedding, appearance_tag) VALUES (?, ?, ?)",
                (face_id, json.dumps(emb_list), appearance_tag)
            )
            conn.commit()
        finally:
            conn.close()


def get_all_embeddings():
    _ensure_initialized()
    with _db_lock:
        conn = get_db_connection()
        try:
            cursor = conn.cursor()
            cursor.execute("SELECT face_id, embedding, appearance_tag FROM face_embeddings")
            rows = cursor.fetchall()
        finally:
            conn.close()

    result = []
    for row in rows:
        face_id = row["face_id"]
        raw = json.loads(row["embedding"])
        if len(raw) == 128:
            emb = np.array(raw, dtype=np.float32).reshape(1, -1)
            if np.linalg.norm(emb) > 0:
                result.append((face_id, emb, row["appearance_tag"]))
    return result


def find_best_match(query_embedding: np.ndarray, threshold: float = 0.35, appearance_shift_threshold: float = 0.48):
    """
    Compares query_embedding against all stored multi-template embeddings using Cosine Similarity.
    """
    all_embeddings = get_all_embeddings()
    if not all_embeddings:
        return None, 1.0, False, 'none'

    q_flat = query_embedding.flatten()
    q_norm = np.linalg.norm(q_flat)
    if q_norm > 0:
        q_flat = q_flat / q_norm

    subject_templates: dict[str, list[np.ndarray]] = {}
    for face_id, stored_emb, tag in all_embeddings:
        s_flat = stored_emb.flatten()
        if len(q_flat) != len(s_flat):
            continue
        s_norm = np.linalg.norm(s_flat)
        if s_norm > 0:
            s_flat = s_flat / s_norm
        subject_templates.setdefault(face_id, []).append(s_flat)

    if not subject_templates:
        return None, 1.0, False, 'none'

    subject_scores = []
    for face_id, templates in subject_templates.items():
        min_subj_dist = 1.0
        for t in templates:
            cos_sim = float(np.dot(q_flat, t))
            cos_sim = max(-1.0, min(1.0, cos_sim))
            dist = 1.0 - cos_sim
            if dist < min_subj_dist:
                min_subj_dist = dist
        subject_scores.append((face_id, min_subj_dist))

    subject_scores.sort(key=lambda x: x[1])

    best_match_id, min_distance = subject_scores[0]
    second_min_distance = subject_scores[1][1] if len(subject_scores) > 1 else 1.0

    is_ambiguous = False
    if len(subject_scores) > 1 and min_distance > threshold and min_distance <= appearance_shift_threshold:
        if (second_min_distance - min_distance) < 0.01 and second_min_distance <= appearance_shift_threshold:
            is_ambiguous = True

    if not is_ambiguous:
        if min_distance <= threshold:
            return best_match_id, min_distance, False, 'exact'
        elif min_distance <= appearance_shift_threshold:
            return best_match_id, min_distance, False, 'appearance_shift'

    if is_ambiguous:
        return best_match_id, min_distance, True, 'ambiguous'

    return None, min_distance, False, 'none'


def delete_embedding(face_id: str) -> bool:
    """
    Deletes a face embedding by face_id.
    Returns True if a record was deleted, False if not found.
    """
    _ensure_initialized()
    with _db_lock:
        conn = get_db_connection()
        try:
            cursor = conn.cursor()
            cursor.execute("DELETE FROM face_embeddings WHERE face_id = ?", (face_id,))
            deleted = cursor.rowcount > 0
            conn.commit()
            return deleted
        finally:
            conn.close()
