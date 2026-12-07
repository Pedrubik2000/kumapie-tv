# kumapie

An immersion app for watching shows in the language being learned, mining words into cards, and keeping
several devices (TVs, tablet, phone) in step.

## Device sync

**Device**:
One install of kumapie on a TV, tablet or phone, with its own id. Each **Device** keeps its own cards.
_Avoid_: client, box

**Hub**:
The **Device** that answers sync requests and holds the merged history of every paired **Device**.
_Avoid_: server, master

**Exchange**:
One sync round between a **Device** and the **Hub**: the **Device** sends what the **Hub** lacks and takes back
what it lacks itself.
_Avoid_: upload, sync pass

**Sync bookmark**:
A **Device**'s saved record of what the **Hub** already holds from it, so the next **Exchange** sends only
what is new.
_Avoid_: since, upto, cursor

## Watching

**Streamed episode**:
An episode played from an addon's link on the **Device** itself, without the PC.
_Avoid_: alone stream, no-PC episode
