Easy: 
- Customizing borders, new css theme
**DONE**
- Let users choose how often the video is sampled, instead of always sampling once per second.

**DONE**
Goal: how many seconds that color appear (front end shows up), processing history, video uploads 

- Allow users to upload their own videos instead of manually adding them to the server's videos folder.
- Display how many sampled seconds the selected color was detected and the percentage of sampled frames in which it appeared.

** DONE**
- Keep a history of processed videos and allow users to access previous CSV results. >> CSV result caching 


Stretch: real-time tracking of multiple colors/ video tracking of multiple colors 
- Allow users to select a rectangular area of the video with their mouse and only track colors within that area.
- Improve tracking accuracy by detecting sudden, unrealistic changes in centroid location, such as when the tracker switches from the salamander to a shadow. (I like this ideas)
- Reuse existing CSV results when the same unchanged video is processed with the same settings instead of processing it again.

Impossible: Build an intelligent real-time video tracking system that automatically recognizes and follows multiple animals, even when they move out of frame, overlap, or appear under different lighting conditions, without requiring users to select a target color.


Frontend redesign: pastel colors, loading indicators, clear error, front end shows up the answer/input for how many seconds that color appear next to download button.
Presentation: Readable statistics, easy downloadable button (?)
