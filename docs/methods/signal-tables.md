# Measurement tables and original signal CSV, version 1

Open a finished movement in history. For a strength-only pulse recording, open **Heart rate and RR during strength training** below the pulse graph. Separately recorded channels have their own start times and files. **Measurement tables** shows ten rows at a time.
Previous, Next and the page slider change the displayed page. Marking rows selects them across pages.
A series or filter change clears the selection. The CSV contains the selected rows in table order or
all rows of the current filter when none are marked. The file picker uses the selection in effect when
it opened. The eye hides RR and HRV readings on screen only. CSV files are unencrypted and GPS rows
include precise coordinates.

## Table values

Time on screen uses the session zone, including the UTC offset. Times in CSV are UTC ISO 8601 instants.
The effective [training end](training-time-edits.md) limits the source data by receipt time for heart
rate and RR and by fix time for GPS. A sample at the end can appear in the raw table. Active heart
rate and RR calculations use half-open intervals. Recording sequence can also qualify a GPS fix at
a boundary, as described in the [distance filter](distance-filter.md).

The selected-row CSV uses [athlete-table-csv/1](../formats/table-csv.md). All views start with
`time_utc,status,gap_until_utc`. The filter metadata names the method, view and scope.
An empty cell means missing or inapplicable. Screen rounding does not change the stored values.

| View | Further columns and rules |
| --- | --- |
| `signals-hr` | `heart_rate [bpm]`, `contact` (true, false, empty if unknown). The filter keeps positive values in active time unless contact was explicitly false. Raw rows can also have status INACTIVE, NO_CONTACT or INVALID. |
| `signals-rr` | `rr [ms]` or `nn [ms]`, `rr [1/1024 s]` (raw only), `segment` (zero-based when assigned). Raw and corrected series have independent rows because splits and merges change the count. Status follows [RR correction v4](rr-correction-and-hrv.md), including KEPT, MISSED_SPLIT, EXTRA_MERGED, LONG_REPLACED, SHORT_REPLACED, REMOVED_IMPOSSIBLE, NO_CONTACT, SHORT_SEGMENT and INACTIVE. Time is the estimated beat time. |
| `signals-hrv` | `rmssd [ms]`, `start_utc`, `end_utc`, `beats [count]`, `corrected [count]`. [HRV v2](rr-correction-and-hrv.md) places 60 s windows at their midpoint every 10 s within a segment. INVALID_WINDOW means over 5 % corrected intervals or no adjacent pair. The RMSSD cell stays empty. |
| `signals-gps` | `latitude [deg]`, `longitude [deg]`, `accuracy [m]`, `speed [m/s]`, `pace [s/km]`, `altitude_msl [m]`, `altitude_wgs84 [m]`. Raw rows include INACTIVE and REJECTED fixes. The filtered view keeps fixes accepted by track v2. Both heights are individual measurements, before any elevation-profile smoothing. |

For GPS, raw speed is the receiver value. Filtered speed uses the last 10 s within the segment,
starting over after a gap above 5 s. At least two fixes are required. The calculation averages
receiver speeds when all are available, otherwise it divides the sum of step distances by the time
between the first and last fix. Speeds above the sport limit are excluded. Pace in seconds per kilometre
is 1000 divided by speed in m/s, available at 0.3 m/s or above.

**Gaps only** keeps recorded PAUSE, INTERRUPTED and series-specific SENSOR_LOST or GPS_LOST events,
SPACING rows and invalid HRV windows. Events have a timestamp and no inferred duration. SPACING
records two observed times within one active interval, over 5 s apart for valid heart rates or accepted
GPS fixes. For RR and HRV it reports a delay exceeding the next interval by more than 2 s between
eligible beat times. The recorded event and the observed spacing can describe the same interruption.
They must not be added together. Filtering and selecting rows never create a new gap. There is no
interpolation or assumed missing tail.

## Full series

**Export or remove raw files** offers a separate document for each available series. This export ignores
table selection and includes pauses and packets beyond the effective end. See the [original storage
format](../formats/raw-stream-format.md). CSV is UTF-8 with a single header, comma separators, decimal
point, LF line endings and empty missing values. Use integer columns when importing nanoseconds into
analysis software. Spreadsheet programs may round large integers.

Common columns in order are `seq,received_utc,received_utc_ms,received_elapsed_ns,after_end`.
The sequence is shared by the session. The formatted instant and Unix milliseconds both refer to the
packet receipt on the session clock. Elapsed nanoseconds refer to the original monotonic clock.
`after_end` is true exactly when receipt is later than the effective end. All samples of one packet
share this flag. Sensor time and estimated beat time are separate clocks.

| Series | Remaining columns in order |
| --- | --- |
| RR | `index_in_packet,beat_utc,rr_1024_s,rr_ms,bpm,contact`. One row per unsigned tick count in packet order, index from zero. Each tick is 1/1024 s. Estimated beat time is receipt minus the sum of subsequent intervals in the packet rounded to whole ms. Contact is true, false or empty. The query pages through 256 packets by sequence. |
| ECG | `frame,index_in_frame,sensor_ns,ecg_uV,sample_rate_hz,resolution_bits,range_g,channels`. Voltage in microvolts. |
| Acceleration | `frame,index_in_frame,sensor_ns,x_mG,y_mG,z_mG,sample_rate_hz,resolution_bits,range_g,channels`. Each axis in thousandths of standard gravity. |

Frame and sample indices start at zero. Sensor timestamps and all sample integers are unchanged.
The final four fields come from the file header. Multiple settings use a quoted comma-separated list.
The reader streams one frame at a time, with the codec limit of 16 MiB per encoded frame and a
64 KiB header limit. A retried write with the same sequence is retained with a distinct physical frame
number. For one observation per logical frame, keep only the first frame of each sequence. A damaged
tail or a file shorter than the committed byte count produces an incomplete-export warning. An unreadable header,
no readable frames or a write error means the export failed. Discard any partial document.
CSV does not replace a full app backup.

## Removing a file

Only the ECG or acceleration file of the selected finished movement can be removed. The confirmation
identifies the movement, channel and disk size. Cancelling leaves the file and database unchanged.
The operation checks the file path, size, modification time and completed state again. It waits for the
snapshot lock and refuses a running backup, pending restore or recording of this movement.

The database transaction removes just this channel and rejects any remaining reference to the same
path. Only after commit does the app unlink the file. If the process dies between those steps, the
file is still discovered on disk and included by the backup snapshot scanner for this session. It can
be exported or removed after renewed confirmation. No restart silently finishes a deletion. A completed
deletion leaves training, RR, other channels and existing exports and backups untouched. A subsequent
backup omits the deleted file. Restoring a previous full backup replaces the app's entire dataset.

Reference tests are `SignalTableTest` and `RawSignalFilesTest`. Device checks should cover a cancelled
picker and deletion dialog, file-provider failure, a concurrent backup and restoring backups taken
before and after removing one channel.
