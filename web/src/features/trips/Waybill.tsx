import { createPortal } from 'react-dom';
import { Printer } from 'lucide-react';
import type { TripResponse } from '../../api/types';
import { Wordmark } from '../../components/common/Wordmark';
import { demoMode } from '../../demo/mode';
import { formatTimestamp } from '../../lib/format';
import './waybill.css';

// Keep the printed copy limited to the information needed at the two stops.
type WaybillData = Pick<
  TripResponse,
  'code' | 'origin' | 'destination' | 'vehiclePlate' | 'status' | 'startedAt' | 'completedAt'
>;

function WaybillSheet({ trip }: { trip: WaybillData }) {
  const cancelled = trip.status === 'CANCELLED';
  return (
    <article className="consignment">
      <div className="consignment-top">
        <Wordmark />
        <span>{demoMode ? 'Sample waybill' : 'Waybill'}</span>
      </div>
      <h3>{trip.code}</h3>
      <div className="consignment-fields">
        <div>
          <small>Vehicle</small>
          <b>{trip.vehiclePlate}</b>
        </div>
        <div>
          <small>Trip status</small>
          <b>{trip.status.replace('_', ' ')}</b>
        </div>
      </div>
      <div className="consignment-route">
        <div>
          <small>01 / Pickup</small>
          <strong>{trip.origin}</strong>
          {trip.startedAt && <time>{formatTimestamp(trip.startedAt)}</time>}
        </div>
        <div>
          <small>02 / Delivery</small>
          <strong>{trip.destination}</strong>
          {trip.completedAt && <time>{formatTimestamp(trip.completedAt)}</time>}
        </div>
      </div>
      {cancelled ? (
        <strong className="consignment-void">Cancelled · Do not dispatch</strong>
      ) : (
        <div className="consignment-receipt">
          <small>Handover notes</small>
          <div />
          <div className="consignment-fields">
            <small>Recipient name</small>
            <small>Signature and date</small>
          </div>
        </div>
      )}
      <div className="consignment-end">
        {demoMode ? 'SAMPLE · ' : ''}
        {trip.code}
      </div>
    </article>
  );
}

export function Waybill({ trip }: { trip: WaybillData }) {
  return (
    <>
      <section className="consignment-preview">
        <button
          type="button"
          onClick={() => window.print()}
          className="flex items-center gap-2 text-xs font-bold"
        >
          <Printer size={16} /> Print waybill
        </button>
        <WaybillSheet trip={trip} />
      </section>
      {createPortal(
        <div className="consignment-print">
          <WaybillSheet trip={trip} />
        </div>,
        document.body
      )}
    </>
  );
}
