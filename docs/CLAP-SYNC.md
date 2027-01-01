# Sync with the clap

`tools/clap-sync.py` gives recordings without timecode the right start time. Needs a computer with [uv](https://docs.astral.sh/uv/).

    uv run tools/clap-sync.py F8N.WAV A.WAV B.WAV -o synced

The first file is from the F8n Pro, with timecode. The others are copied to the folder `synced`, and the copies get the start time (BWF
TimeReference, and iXML if the file has it). Originals are only read, and a file that is already in the folder is never written over.

- Clap once when all are rolling, and once more at the end: then the drift is told too. It is not corrected.
- A phone's clap is the same in every take. So the program also compares up to 40 loud moments around it, mostly words, and asks that they agree.
  If they do not, it says UNCERTAIN and makes no copy. Let people speak near the microphones within the first minutes.
- Sound takes 3 ms for each metre. A lavalier 10 m from the slate comes 29 ms late, which is most of a frame.
- It looks for the clap in the first two minutes of the first file. `--within 300` looks for longer.

**Tried on made-up recordings only** (`uv run tools/test_clap_sync.py`): three recorders with drift, 48 and 96 kHz, echo and noise. Of 40 scenes, 39
were placed, the worst 8.7 ms wrong (a frame at 25 fps is 40 ms), and 1 was called uncertain. Of 40 pairs that did not belong together, none was
matched. **Not tried:** files from real recorders, and files split at 2 or 4 GB (sync the first part).
