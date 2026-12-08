import { useCallback, useEffect, useRef, useState } from 'react';
import { readSetup } from './requests';

export function useAdminSetup() {
  const generation = useRef(0);
  const [registrationOpen, setRegistrationOpen] = useState<boolean | null>(null);
  const [setupLoading, setSetupLoading] = useState(true);
  const [setupError, setSetupError] = useState('');
  const refreshSetup = useCallback(async () => {
    const request = ++generation.current;
    setSetupLoading(true);
    setSetupError('');
    setRegistrationOpen(null);
    try {
      const setup = await readSetup();
      if (request === generation.current) setRegistrationOpen(setup.registrationOpen);
    } catch (error) {
      if (request === generation.current) setSetupError((error as Error).message);
    } finally {
      if (request === generation.current) setSetupLoading(false);
    }
  }, []);
  useEffect(() => {
    void refreshSetup();
  }, [refreshSetup]);
  const completeRegistration = () => {
    generation.current++;
    setRegistrationOpen(false);
    setSetupError('');
    setSetupLoading(false);
  };
  return { registrationOpen, setupLoading, setupError, refreshSetup, completeRegistration };
}
