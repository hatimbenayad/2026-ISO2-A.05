package es.uclm.esi.iso2.server.audit.persistence;

/** Gives a copy of the current data of the server, so it can be backed up. */
public interface ISnapshotSource {
    byte[] exportSnapshot();
}
