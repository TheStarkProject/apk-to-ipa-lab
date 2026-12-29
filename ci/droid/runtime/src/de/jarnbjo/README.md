# j-ogg (Ogg and Vorbis decoding)

The `ogg`, `vorbis` and `util/io` packages of j-ogg 1.0.0 by Tor-Einar Jarnbjo (http://j-ogg.de), copied from its
Maven sources (`de.jarnbjo:j-ogg-all:1.0.0`). Licence, as the project states it: free and commercial use,
modification and redistribution with attribution. Copyright 2002-2004 Tor-Einar Jarnbjo.

Android-lite uses it to decode Ogg Vorbis sound (`lab.droid.Ogg`), which iPhone's players can't read.
Changes: the Swing and AWT imports in `IdentificationHeader` removed (unused), and `VorbisStream.getNextAudioPacket` reads
the next packet after one it can't decode instead of retrying the same one for ever, and `AudioPacket` remakes its shared window cache when the block sizes change (a 512/1024 file after a 256/2048 one decoded wrongly).
