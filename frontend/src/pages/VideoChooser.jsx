
import { useEffect, useState } from 'react';

import VideoList from '../components/VideoList';
import withRequestState from '../hoc/withRequestState';

import { Container, Paper, Stack, Typography, Chip, Divider, Box } from '@mui/material';


// Create the enhanced component outside VideoChooser.
const VideoListWithRequestState = withRequestState(VideoList);

export default function VideoChooser() {
  const [vids, setVids] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    // console.trace('Current call stack:');
    const controller = new AbortController();

    async function fetchVideos() {
      setLoading(true);
      setError(null);

      try {
        const result = await fetch(
          `${import.meta.env.VITE_API_URL}/api/videos`,
          { signal: controller.signal }
        );

        if (!result.ok) {
          throw new Error('Failed to fetch videos');
        }

        const vidsObj = await result.json();

        if (!Array.isArray(vidsObj.availableVideos)) {
          throw new Error('Invalid video list response');
        }

        if (!controller.signal.aborted) {
          setVids(vidsObj.availableVideos);
        }

      } catch (err) {
        if (!controller.signal.aborted) {
          setError(err.message);
        }

      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }

    fetchVideos();

    return () => controller.abort();
  }, []);

  return (
  <Container maxWidth="lg" sx={{ py: 4 }}>

      <Paper elevation={3} sx={{ p: 3, borderRadius: 2 }}>

          <Stack spacing={3}>

              <Stack
                  direction="row"
                  justifyContent="space-between"
                  alignItems="center"
              >
                  <Box>
                      <Typography variant="h4" fontWeight={600}>
                          Available Videos
                      </Typography>

                      <Typography variant="body2" color="text.secondary">
                          Select a video to preview and configure centroid detection.
                      </Typography>
                  </Box>

                  {!loading && !error && (
                      <Chip
                          label={`${vids.length} Videos`}
                          color="primary"
                          variant="outlined"
                      />
                  )}
              </Stack>

              <Divider />

              <VideoListWithRequestState
                  videos={vids}
                  loading={loading}
                  error={error}
              />

          </Stack>

      </Paper>

  </Container>
  );
}
