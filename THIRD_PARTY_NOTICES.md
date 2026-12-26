# Third-party notices

## Cemu motion-fusion reference

Musely's `bridge/input_mapping.py` contains an independent Python
implementation of the motion-fusion approach used by Cemu's
`src/input/motion/Mahony.h`.

Cemu is copyright its contributors and is licensed under the Mozilla Public
License 2.0. The original project is available at:

<https://github.com/cemu-project/Cemu>

The Cemu source license is available at:

<https://github.com/cemu-project/Cemu/blob/main/LICENSE.txt>

## SDL Game Controller Database

The project design references the community-maintained SDL controller mapping
database for future native Linux controller support:

<https://github.com/mdqinc/SDL_GameControllerDB>

The database uses the zlib license. If mapping data is redistributed with
Musely, its license notice must remain included and altered mapping files must
be clearly marked.

## VoidLink and Moonlight iOS

Musely's planned Steam Deck Quick Access experience is inspired by VoidLink's
customizable controller overlays, gesture-oriented controls, and stream-side
toolbox UX. No VoidLink or Moonlight iOS source code is included in Musely.

VoidLink is a GPLv3 fork of Moonlight iOS. The projects are credited here as
design references only:

- <https://github.com/waruhachi/VoidLink>
- <https://github.com/moonlight-stream/moonlight-ios>

Any future code copied from either project would require a separate license
review and preservation of the applicable GPLv3 notices and source obligations.
