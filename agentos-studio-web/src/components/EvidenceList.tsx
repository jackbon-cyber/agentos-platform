// d:\myproject\agentos-platform\agentos-studio-web\src\components\EvidenceList.tsx
import { List, Tag } from 'antd';
import type { ContextEvidence } from '../api/types';

/**
 * 证据链列表。
 *
 * 为什么要展示证据：语义子图若无法说明「为什么包含这个对象」，
 * 业务方就无法信任 Agent 的判断依据。
 */
export function EvidenceList({ evidence }: { evidence: ContextEvidence[] }) {
  return (
    <List
      data-testid="evidence-list"
      size="small"
      bordered
      dataSource={evidence}
      renderItem={(item) => (
        <List.Item>
          <span>{item.subject}</span>
          <Tag>{item.source}</Tag>
          <Tag color="blue">{item.modelVersion}</Tag>
        </List.Item>
      )}
    />
  );
}
