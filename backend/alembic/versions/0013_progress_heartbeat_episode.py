"""进度心跳与回溯源改进

- `progress` 增加 `is_playing` / `heartbeat_at`：播放中每分钟上报，超时自动视为暂停。
- `progress_history` 增加 `episode_key`：同一集只保留一条回溯点，跨集才新增。

Revision ID: 0013
Revises: 0012
Create Date: 2026-12-21
"""

from __future__ import annotations

import sqlalchemy as sa
from alembic import op

revision = "0013"
down_revision = "0012"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.add_column(
        "progress",
        sa.Column(
            "is_playing",
            sa.Boolean(),
            nullable=False,
            server_default="0",
        ),
    )
    op.add_column(
        "progress",
        sa.Column(
            "heartbeat_at",
            sa.Integer(),
            nullable=False,
            server_default="0",
        ),
    )
    op.add_column(
        "progress_history",
        sa.Column(
            "episode_key",
            sa.Text(),
            nullable=False,
            server_default="",
        ),
    )


def downgrade() -> None:
    op.drop_column("progress_history", "episode_key")
    op.drop_column("progress", "heartbeat_at")
    op.drop_column("progress", "is_playing")
