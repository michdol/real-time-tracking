package idempotency

import cats.effect.IO


/** Deduplication store used to track processed events and avoid duplicate
  * publishing.
  */
trait IdempotencyStore {

  /** Checks whether an `eventId` has already been processed and recorded.
    *
    * @param eventId
    *   deterministic identifier of the normalized event
    * @return
    *   `true` if the `eventId` already exists in the store (caller should skip
    *   publishing), `false` if it has not been processed yet. Fails the `IO` on
    *   underlying storage/network errors so Kafka offsets are not committed.
    */
  def exists(eventId: String): IO[Boolean]

  /** Persists an `eventId` in the store after the event has been published
    * downstream.
    *
    * @param eventId
    *   deterministic identifier of the normalized event
    * @return
    *   an `IO` that completes once the record is stored; fails the `IO` on
    *   storage/network errors so Kafka offsets are not committed
    */
  def record(eventId: String): IO[Unit]
}
