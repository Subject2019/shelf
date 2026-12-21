"""收听进度合并。

同一账号同一本书共享 `progress` 表的一行。规则：

- 客户端播放中每分钟上报一次（`playing=true`），暂停/退出时上报 `playing=false`；
- 服务端保存最后上报的位置与心跳时间，超过 `HEARTBEAT_TTL_SEC` 未上报视为暂停，
  位置保留在最后一次心跳处；
- 同设备重复/迟到的旧时间戳直接拒绝（幂等）；
- 其它设备的正常上报按最后写入胜，不再因设备时钟偏差或位置回退拒绝；
- 另一台设备仍在活跃播放（租约未过期）时，拒绝暂停设备发来的非显式上报，
  避免已暂停设备覆盖正在收听的进度；
- 用户显式跳转（拖进度条/点章节）始终采纳。
"""

from __future__ import annotations

from dataclasses import dataclass

from app.models import Track

MAX_CLOCK_SKEW_SEC = 300
HEARTBEAT_INTERVAL_SEC = 60
HEARTBEAT_TTL_SEC = 120


@dataclass(frozen=True, slots=True)
class ProgressState:
    position_sec: float
    track_id: int | None
    client_updated_at: int
    device_id: str | None = None
    is_playing: bool = False
    heartbeat_at: int = 0


@dataclass(frozen=True, slots=True)
class MergeDecision:
    accepted: bool
    position_sec: float
    track_id: int | None
    client_updated_at: int
    device_id: str | None = None
    is_playing: bool = False


def sane_timestamp(client_updated_at: int, server_now: int) -> int:
    """设备时钟偏差超过 5 分钟时改用服务器时间，防止单设备永久压制其它设备。"""
    if abs(client_updated_at - server_now) > MAX_CLOCK_SKEW_SEC:
        return server_now
    return client_updated_at


def effective_playing(is_playing: bool, heartbeat_at: int, server_now: int) -> bool:
    """心跳租约仍有效才算正在播放；超时后按暂停处理（位置保留在最后一次心跳）。"""
    if not is_playing or heartbeat_at <= 0:
        return False
    return server_now - heartbeat_at <= HEARTBEAT_TTL_SEC


def merge_progress(
    old: ProgressState | None,
    new: ProgressState,
    *,
    server_now: int,
    explicit_seek: bool,
) -> MergeDecision:
    new_ts = sane_timestamp(new.client_updated_at, server_now)
    accepted = ProgressState(
        position_sec=new.position_sec,
        track_id=new.track_id,
        client_updated_at=new_ts,
        device_id=new.device_id,
        is_playing=new.is_playing,
        heartbeat_at=server_now if new.is_playing else 0,
    )
    if old is None:
        return _accept(accepted)
    if explicit_seek:
        return _accept(accepted)

    # 同设备重复/迟到的上报：时间戳不前进则拒绝（天然幂等）。
    if new.device_id == old.device_id and new_ts <= old.client_updated_at:
        return _keep(old)

    # 另一台设备仍在活跃播放时，暂停设备不要覆盖当前收听位置。
    if (
        effective_playing(old.is_playing, old.heartbeat_at, server_now)
        and not new.is_playing
        and old.device_id is not None
        and new.device_id is not None
        and old.device_id != new.device_id
    ):
        return _keep(old)

    # 最后写入胜：切换设备、正常回听、跨集都按用户当前操作更新共享进度。
    return _accept(accepted)


def _accept(new: ProgressState) -> MergeDecision:
    return MergeDecision(
        True,
        new.position_sec,
        new.track_id,
        new.client_updated_at,
        new.device_id,
        new.is_playing,
    )


def _keep(old: ProgressState) -> MergeDecision:
    return MergeDecision(
        False,
        old.position_sec,
        old.track_id,
        old.client_updated_at,
        old.device_id,
        old.is_playing,
    )


def resolve_episode_key(
    *,
    position_sec: float,
    track_id: int | None,
    tracks: list[Track],
    chapters: list,
) -> str:
    """当前进度所属的「一集」标识。

    与客户端口径一致：单音轨且有章节的书按章节切集，其余按音轨切集。
    """
    if len(tracks) == 1 and chapters:
        found = chapters[0]
        for chapter in chapters:
            if chapter.start_sec <= position_sec + 0.01:
                found = chapter
            else:
                break
        chapter_id = getattr(found, "id", None)
        if chapter_id is not None:
            return f"chapter:{chapter_id}"
        return f"chapter_idx:{getattr(found, 'idx', 0)}"
    if track_id is not None:
        return f"track:{track_id}"
    return "book"


def track_start_offsets(tracks: list[Track]) -> dict[int, float]:
    """全书绝对起点：按轨顺序累加时长（CUE 分轨的 duration 已是差值）。"""
    offsets: dict[int, float] = {}
    cursor = 0.0
    for track in tracks:
        offsets[track.id] = cursor
        cursor += track.duration_sec
    return offsets


def locate_track(
    offsets: dict[int, float], tracks: list[Track], position_sec: float
) -> int | None:
    if not tracks:
        return None
    for track in tracks:
        if position_sec < offsets[track.id] + track.duration_sec:
            return track.id
    return tracks[-1].id


def track_position(position_sec: float, track_start: float) -> float:
    return max(0.0, position_sec - track_start)
