import { useCallback, useEffect, useState } from 'react';
import { api } from './api';
import { ArenaView } from './components/ArenaView';
import { Header, type ActiveTab } from './components/Header';
import { LabView } from './components/LabView';
import { RepertoireView } from './components/RepertoireView';
import type { SystemCapabilities } from './types';

export function App() {
  const [activeTab, setActiveTab] = useState<ActiveTab>('lab');
  const [dueCount, setDueCount] = useState(0);
  const [hasDiagnosticPending, setHasDiagnosticPending] = useState(false);
  const [focusCardId, setFocusCardId] = useState<string | null>(null);
  const [capabilities, setCapabilities] = useState<SystemCapabilities | null>(null);

  const refreshQueueMeta = useCallback(async () => {
    try {
      const queue = await api.getQueue();
      setDueCount(queue.totalDue);
      setHasDiagnosticPending(queue.cards.some((c) => c.originType === 'GAME_DIAGNOSTIC'));
    } catch {
      // ignora en refresco pasivo
    }
  }, []);

  useEffect(() => {
    void refreshQueueMeta();
    void api.getCapabilities().then(setCapabilities).catch(() => setCapabilities(null));
  }, [refreshQueueMeta]);

  const handlePracticeCard = (cardId: string) => {
    setFocusCardId(cardId);
    setActiveTab('arena');
  };

  return (
    <div className="min-h-screen flex flex-col bg-surface text-on-surface">
      <Header
        activeTab={activeTab}
        onTabChange={setActiveTab}
        dueCount={dueCount}
        hasDiagnosticPending={hasDiagnosticPending}
        capabilities={capabilities}
      />

      {activeTab === 'lab' && (
        <LabView
          onPracticeCard={handlePracticeCard}
          onDataChanged={refreshQueueMeta}
        />
      )}

      {activeTab === 'repertoires' && (
        <RepertoireView onDataChanged={refreshQueueMeta} />
      )}

      {activeTab === 'arena' && (
        <ArenaView
          focusCardId={focusCardId}
          onClearFocus={() => setFocusCardId(null)}
          onQueueChanged={refreshQueueMeta}
        />
      )}
    </div>
  );
}