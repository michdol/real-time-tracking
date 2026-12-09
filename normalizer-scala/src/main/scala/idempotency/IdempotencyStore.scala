package idempotency

import cats.effect.IO


/** Atomic deduplication store used to guarantee idempotent event processing. */
trait IdempotencyStore {

  /** Attempts to atomically claim an `eventId` before publishing downstream.
    *
    * @param eventId
    *   deterministic identifier of the normalized event
    * @return
    *   `true` if the `eventId` was newly recorded (caller should publish),
    *   `false` if it was already processed (caller should skip publishing).
    *   Fails the `IO` on underlying storage/network errors so Kafka offsets are
    *   not committed.
    */
  def tryAcquire(eventId: String): IO[Boolean]
}
