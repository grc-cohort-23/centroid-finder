Backend Processor (Java), would be a new .jar
- Take an image
- ImageBinner (instead of Binarizer) that bins pixels
    - Would give a binned array like: [0 - Nothing, 1 - Red, 2 - Green, 3 - Black, ...]
- BinGroupFinder that groups matching numbers
    - Would take the binned array as input
- Creates a CSV of all the coordinates

Backend Request Handler (JavaScript)
- Processing Request
    - Starts processing tasks for images (like with the video processor)
    - Respond with the job's UUID for referencing later
    - **Phase 3**: Takes a color key as input
- Status Request
    - Checks the given job's UUID's status
    - Respond with status, and CSV **data** (not the CSV file)

Front-End Fruit Ninja (The Game)
- The Fruit Ninja game
- **Phase 4**: Replaced with actual Fruit Ninja

Intermediary Thing (???)
- The part that determines what to do
- Requests image processing, saving the response UUID
- Waits for response of status request to be done (and contain CSV data)
- **Phase 1**
    - This is part of the Front-End
    - Directly calls the slicePosition function based on back-end CSV data.
- **Phase 2**
    - Still part of the Front-End
    - Forms an action/command from back-end CSV data
    - Calls function that processes action to game
        - Example: doAction("slice x y") -> if (arg[0] = slice) slicePosition(arg[1], arg[2])
- **Phase 3**
    - No longer Front-End; Ran on a user's computer
    - doAction no longer calls front-end method; doAction moves and controls the mouse
- **Phase 4**
    - Make it smart enough to play the actual Fruit Ninja :]