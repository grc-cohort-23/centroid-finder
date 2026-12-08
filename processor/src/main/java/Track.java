/**
 * One tracked object as it appears in one frame: the id the tracker gave it and where it was
 * detected. The same id on later frames means the tracker believes it is the same object.
 *
 * @param id a positive number that stays the same for one object for the whole video
 * @param detection the detection this track was matched to in the current frame
 */
public record Track(int id, Detection detection) {}
