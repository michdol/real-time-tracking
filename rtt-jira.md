## Maritime Logistics Project Tracker

### Core Components
1. **Edge Ingestion** - FastAPI endpoint for raw event ingestion → Kafka (Redpanda)
2. **Kafka Hub** - Central event-driven architecture (EDA) backbone
3. **Carrier Normalizers** - Per-carrier event standardization → DCSA-compliant events → Kafka
4. **Real-Time Tracking** - Container/order location storage (future)
5. **Order Search** - Frontend API for order lookup (future)

### Tech Stack
- Backend: FastAPI (Python 3.13) + Kafka/Redpanda
- Frontend: React + Vite (TypeScript)
- Data: DynamoDB
- Dev: Docker Compose

### DCSA Track & Trace
- Standards: [dcsa.org/standards/track-and-trace](https://dcsa.org/standards/track-and-trace)
- API Specs: [reference.dcsa.org/track-and-trace](https://reference.dcsa.org/content/standards/releases/track-and-trace)
- Commercial Schedules API: [maersk.com/dcsa](https://developer.maersk.com/catalogue/ocean-commercial-schedules-dcsa)

### Next Steps
- [ ] Finalize normalizer architecture
- [ ] Implement Kafka stream processing
- [ ] Design real-time tracking schema
- [ ] Create frontend API endpoints

### Current Progress
1. Edge ingestion: ✅ Working (needs polishing)
2. Kafka hub: ⏳ Work in progress
3. Real-time tracking: ⚠️ Not started
4. Order search: ⚠️ Not started
- [ ] Finalize normalizer architecture
- [ ] Implement Kafka stream processing
- [ ] Design real-time tracking schema
- [ ] Create frontend API endpoints

### Resources
- DCSA Track & Trace 3.0.0: IoT/reefer event types
- UN/CEFACT alignment for global interoperability
- Kafka/Redpanda docker-compose setup
