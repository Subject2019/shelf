"""账号进度回溯点。

权威进度只有一条（`progress` 表主键 `user_id + book_id`）。这里按「集」记回溯点：
同一集内不同时间的上报只刷新同一条（位置与时间跟着走），只有跨集才新增；
始终最多保留 7 条（超出淘汰最旧）。这样反复暂停/心跳不会产生大量同集重复记录。
"""

from __future__ import annotations

from sqlalchemy import delete, select
from sqlalchemy.orm import Session

from app.models import ProgressHistory

HISTORY_LIMIT = 7


def record_checkpoint(
    db: Session,
    *,
    user_id: int,
    book_id: int,
    position_sec: float,
    track_id: int | None,
    device_id: str | None,
    episode_key: str,
    now: int,
) -> ProgressHistory:
    rows = list(
        db.scalars(
            select(ProgressHistory)
            .where(
                ProgressHistory.user_id == user_id,
                ProgressHistory.book_id == book_id,
            )
            .order_by(ProgressHistory.created_at.desc(), ProgressHistory.id.desc())
            .limit(HISTORY_LIMIT)
        )
    )

    # 同一集：合并为一条记录，删除旧行后重建，保证在列表里处于最新位置。
    existing = next((row for row in rows if row.episode_key == episode_key), None)
    remaining = rows
    if existing is not None:
        db.delete(existing)
        db.flush()
        remaining = [row for row in rows if row.id != existing.id]

    row = ProgressHistory(
        user_id=user_id,
        book_id=book_id,
        position_sec=position_sec,
        track_id=track_id,
        device_id=device_id,
        episode_key=episode_key,
        created_at=now,
    )
    db.add(row)
    db.flush()

    # 保留最新的 HISTORY_LIMIT-1 条旧记录 + 刚插入的一条
    keep = [item.id for item in remaining[: HISTORY_LIMIT - 1]] + [row.id]
    db.execute(
        delete(ProgressHistory).where(
            ProgressHistory.user_id == user_id,
            ProgressHistory.book_id == book_id,
            ProgressHistory.id.notin_(keep),
        )
    )
    return row
