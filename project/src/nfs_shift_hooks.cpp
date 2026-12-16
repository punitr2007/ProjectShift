// nfs_shift - ReXGlue Recompiled Project

#include "generated/default/nfs_shift_funcs.h"

#include <rex/ppc/hook.h>

// Skip Bink/FMV intro and cutscene videos while preserving the game's normal
// MovieComplete/OnMovieComplete callbacks and VideoManager state transitions.
// VideoPlayer::IsFinished() (vtable 0x82036CA8) and BinkPlayer::IsFinished()
// return 1 immediately so VideoManager closes the player cleanly on first tick
// and notifies all registered listeners as completed.
REX_STUB_RETURN(sub_82679238, 1);
REX_STUB_RETURN(sub_82678FA0, 1);

// Skip BinkPlayer::AdvanceAndRender() (BinkWait / BinkDoFrame / BinkNextFrame /
// YUV upload) so no video/audio frames are decoded or rendered before cleanup.
REX_STUB_LOG(sub_82679C50, "skipping Bink video frame decode/render");
