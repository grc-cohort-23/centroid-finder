import { useEffect, useMemo, useRef, useState } from 'react'
import { Alert, Button, Stack } from '@mui/material'
import { requestJson, submitSettings } from '../api'
import { estimateProcessingSeconds, formatDuration } from '../utils/timeEstimate'

const pollInterval = 1000

/**
 * Controls for starting a full processing job on the selected video using the
 * current settings, displaying client-side resolution-by-duration time estimates
 * and polling the server until completion.
 *
 * @param {Object} props
 * @param {ProcessingSettings} props.settings - Video filename, target color, and tolerance to process with.
 * @param {PreviewData} [props.preview] - Preview response providing resolution and video duration metadata.
 * @returns {JSX.Element}
 */
export default function ProcessingJob({ settings, preview }) {
  const [job, setJob] = useState({ status: 'idle' })
  const [elapsedSeconds, setElapsedSeconds] = useState(0)
  const submission = useRef(null)
  const activeJobId = job.status === 'processing' ? job.jobId : null
  const isBusy = job.status === 'submitting' || job.status === 'processing'

  const estimatedSeconds = useMemo(() => estimateProcessingSeconds(preview), [preview])

  useEffect(() => () => submission.current?.abort(), [])

  useEffect(() => {
    if (!isBusy) return
    const startedAt = Date.now()
    const timer = setInterval(() => {
      setElapsedSeconds((current) => Math.max(current, Math.floor((Date.now() - startedAt) / 1000)))
    }, 1000)
    return () => clearInterval(timer)
  }, [isBusy])

  useEffect(() => {
    if (!activeJobId) return
    const controller = new AbortController()
    let timer

    async function poll() {
      try {
        const result = await requestJson(`/jobs/${encodeURIComponent(activeJobId)}`, { signal: controller.signal })
        if (controller.signal.aborted) return

        if (typeof result.elapsedSeconds === 'number') {
          setElapsedSeconds((current) => Math.max(current, result.elapsedSeconds))
        }

        if (result.status === 'processing') {
          timer = setTimeout(poll, pollInterval)
        } else {
          setJob((current) => ({ ...current, ...result }))
        }
      } catch (error) {
        if (!controller.signal.aborted) {
          setJob((current) => ({ ...current, status: 'failed', error: error.message }))
        }
      }
    }

    timer = setTimeout(poll, pollInterval)
    return () => {
      controller.abort()
      clearTimeout(timer)
    }
  }, [activeJobId])

  async function startJob() {
    const controller = new AbortController()
    submission.current = controller
    setElapsedSeconds(0)
    setJob({ status: 'submitting', settings })
    try {
      const result = await submitSettings('/jobs', settings, controller.signal)
      if (!controller.signal.aborted) setJob({ ...result, settings })
    } catch (error) {
      if (!controller.signal.aborted) setJob({ status: 'failed', error: error.message, settings })
    }
  }

  const remainingSeconds = estimatedSeconds != null ? Math.max(0, estimatedSeconds - elapsedSeconds) : null

  return (
    <section aria-label="Video processing">
      <Stack spacing={1.5} alignItems="center">
        <Button variant="contained" disabled={isBusy} onClick={startJob}>Process Video with These Settings</Button>
        {estimatedSeconds != null && !isBusy && job.status !== 'completed' && (
          <small>
            Estimated processing time: ~{formatDuration(estimatedSeconds)}
            {preview?.durationSeconds ? ` (${preview.width}×${preview.height} · ${formatDuration(preview.durationSeconds)})` : ''}
          </small>
        )}
        {job.settings && (
          <small>
            Job settings · {job.settings.hexColor} · Threshold {job.settings.tolerance}
          </small>
        )}
        {isBusy && (
          <>
            <p role="status">{job.status === 'submitting' ? 'Starting job…' : 'Processing video…'}</p>
            {estimatedSeconds != null && (
              <small>
                Elapsed: {formatDuration(elapsedSeconds)} ·{' '}
                {remainingSeconds > 0 ? `~${formatDuration(remainingSeconds)} remaining` : 'Finishing soon…'}
              </small>
            )}
          </>
        )}
        {job.status === 'failed' && <Alert severity="error">{job.error}</Alert>}
        {job.status === 'completed' && (
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} alignItems={{ sm: 'center' }}>
            <p role="status">Processing complete.</p>
            <Button color="inherit" href={job.downloadUrl} download>Download CSV</Button>
          </Stack>
        )}
      </Stack>
    </section>
  )
}
