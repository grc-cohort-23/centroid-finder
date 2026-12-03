import { useEffect, useState } from "react";
import { Paper, Stack, Typography, Alert, Button, Box, Divider } from '@mui/material';

export default function JobStatus({ jobId, jobStatus, csvUrl, processError }) {
  const [processTimer, setProcessTimer] = useState(0);
  const [fileSize, setFileSize] = useState(0);
  const [rowCount, setRowCount] = useState(null);

  //A nice timere to track processing time
  useEffect(()=>{
    if(jobStatus === "processing"){
     const pTimer = setInterval(()=>{
        setProcessTimer((prev)=> Math.floor(prev + 1));
      }, 1000)
      return () => clearInterval(pTimer);

    }
    if(csvUrl !== null){
      getFileSize();
      getRowCount();
    }

  }, [jobStatus])

  // gets the size of the csv in bytes via the URL if one is provided!
  async function getFileSize() {
    try {
      const response = await fetch(csvUrl, { method: 'HEAD' });
      
      if (!response.ok) {
        throw new Error(`HTTP error! status: ${response.status}`);
      }

      const contentLength = response.headers.get('Content-Length');
      
      if (contentLength) {
        setFileSize((Number(contentLength)));
      } else {
       console.log('Content-Length header not exposed by server.');
      }
    } catch (err) {
      console.log("ERROR: ", err.message);
    }
  }
  // gets csv row count
  async function getRowCount() {
      try {
          const response = await fetch(csvUrl);

          if (!response.ok) {
              throw new Error(`HTTP error! status: ${response.status}`);
          }

          const csv = await response.text();

          const rows = csv
              .split(/\r?\n/)
              .filter(row => row.trim() !== "");

          setRowCount(Math.max(0, rows.length - 1));

      } catch (err) {
          console.log("ERROR:", err.message);
      }
  }
  return (
    <section aria-live="polite">

      {processError && (
        <p role="alert">{processError}</p>
      )}

      {jobId && (
        <div>
          <p>Job ID: {jobId}</p>

          {jobStatus === "processing" && (

            <p>Processing video... { processTimer} s</p>
          )}

          {jobStatus === "completed" && (
              <Paper elevation={3} sx={{ p: 3, mt: 3, borderRadius: 2 }} >
                  <Stack spacing={3}>

                      <Alert severity="success"> Video processing completed! </Alert>

                      <Stack direction={{ xs: "column", sm: "row" }} spacing={2} >
                          <Box sx={{ p: 2, flex: 1, bgcolor: "action.hover", borderRadius: 2 }}>
                              <Typography variant="body2" color="text.secondary"> Total Processing Time </Typography>
                              <Typography variant="h5"> {processTimer} seconds </Typography>
                          </Box>

                          <Box sx={{ p: 2, flex: 1, bgcolor: "action.hover", borderRadius: 2 }}>
                              <Typography variant="body2" color="text.secondary"> Output CSV Size </Typography>
                              <Typography variant="h5"> {(fileSize / 1000).toFixed(2)} KB </Typography>
                          </Box>
                          <Box sx={{ p: 2, flex: 1, bgcolor: "action.hover", borderRadius: 2 }}>
                              <Typography variant="body2" color="text.secondary"> Total CSV Rows </Typography>
                              <Typography variant="h5"> {rowCount !== null ? rowCount.toLocaleString() : "—" } </Typography> 
                          </Box>
                      </Stack>

                      <Divider />

                      {csvUrl && (
                          <Button
                              variant="contained"
                              component="a"
                              href={csvUrl}
                              download
                              sx={{ alignSelf: "flex-start" }}
                          >
                              Download CSV Results
                          </Button>
                      )}

                  </Stack>
              </Paper>
          )}
          {jobStatus === "failed" && (
            <p>Video processing failed.</p>
          )}
        </div>
      )}

    </section>
  );
}
